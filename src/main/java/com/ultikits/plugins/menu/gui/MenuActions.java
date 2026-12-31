package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.model.ButtonDefinition;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskRetiredException;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.MessageKey;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Ack;
import com.ultikits.ultitools.ui.CloseReason;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiSession;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.audience.Audience;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** One execution path for chest and dialog buttons. */
final class MenuActions {
    private final Player viewer;
    private final UiService ui;
    private final Scheduler scheduler;
    private final Messages messages;
    private final PluginLogger logger;
    private final MenuDefinition menu;
    private final MenuService menuService;
    private final int clickCooldownMs;
    private final LongSupplier nanoTime;
    /** Shared with the menus this one opens: it can still accept a click before the next one shows. */
    private Cooldown cooldown = new Cooldown();
    /** The menu whose button is running its commands or opening its sub-menu now. Server thread only. */
    private static MenuActions dispatching;

    private static final class Cooldown {
        private long lastClickTime;
    }


    MenuActions(UiService ui, Scheduler scheduler, Messages messages, PluginLogger logger, Player player,
                MenuDefinition menu, MenuService menuService, int clickCooldownMs, LongSupplier nanoTime) {
        this.viewer = player;
        this.ui = ui;
        this.scheduler = scheduler;
        this.messages = messages;
        this.logger = logger;
        this.menu = menu;
        this.menuService = menuService;
        this.clickCooldownMs = clickCooldownMs;
        this.nanoTime = nanoTime;
    }

    void inheritCooldown() {
        MenuActions opener = dispatching;
        if (opener != null && opener.viewer.getUniqueId().equals(viewer.getUniqueId())) {
            cooldown = opener.cooldown;
        }
    }

    enum Status { IGNORED, CLOSED, REFUSED, NO_COMMANDS, SENT, UNSUCCESSFUL, REFUNDED, UNCERTAIN }
    record Result(Status status, MenuDefinition target, Text reason) {
        Result(Status status, MenuDefinition target) { this(status, target, null); }
    }

    private CompletionStage<Result> refuse(Text reason) {
        messages.send(viewer, reason);
        return CompletableFuture.completedFuture(new Result(Status.REFUSED, null, reason));
    }

    private static CompletionStage<Result> done(Status status) {
        return CompletableFuture.completedFuture(new Result(status, null));
    }

    MenuActions child(MenuDefinition next) {
        var actions = new MenuActions(ui, scheduler, messages, logger, viewer, next, menuService, clickCooldownMs, nanoTime);
        actions.cooldown = cooldown;
        return actions;
    }

    CompletionStage<Result> click(ButtonDefinition button, UiSession<Ack> session, long arrived, long start) {
        if (cooldown.lastClickTime != 0 && arrived - cooldown.lastClickTime < TimeUnit.MILLISECONDS.toNanos(clickCooldownMs)) {
            return done(Status.IGNORED);
        }
        cooldown.lastClickTime = start;
        Player player = viewer;

        if (!isCurrent(menu)) {
            messages.send(player, messages.key("menu.error.reloaded"));
            session.close();
            return done(Status.CLOSED);
        }

        String permission = button.getPermission();
        if (permission != null && !permission.isEmpty() && !player.hasPermission(permission)) {
            return refuse(Text.of(messages.key("menu.error.no_permission_button")));
        }

        MenuDefinition target = null;
        String openMenu = button.getOpenMenu();
        if (openMenu != null && !openMenu.isEmpty()) {
            target = menuService.getMenu(openMenu);
            if (target == null) {
                return refuse(Text.of(messages.key("menu.error.not_found"), Arg.string("menu", openMenu)));
            }
            if (!MenuAccess.allowOpen(messages, player, target)) {
                return CompletableFuture.completedFuture(new Result(Status.REFUSED, null,
                        Text.of(messages.key("menu.panel.missing"))));
            }
        }

        List<ButtonCommand> preparedPlayer = prepareCommands(button.getPlayerCommands());
        List<ButtonCommand> preparedConsole = prepareCommands(button.getConsoleCommands());
        if (button.getPrice() > 0) {
            List<String> missing = missingCommands(preparedPlayer, preparedConsole);
            if (!missing.isEmpty()) {
                logger.warn(LegacyConfigText.plain(messages.render(messages.key("menu.log.command_missing"),
                        Audience.empty(), Arg.string("menu", menu.getFileName()), Arg.string("button", button.getId()),
                        Arg.string("player", player.getName()), Arg.string("commands", String.join(", ", missing)))));
                return refuse(Text.of(messages.key("menu.error.button_unavailable")));
            }
        }

        Text failureMessage = charge(player, button.getPrice());
        if (failureMessage != null) return refuse(failureMessage);
        Charge charge = new Charge(player, button);

        List<String> playerCommands = expandCommands(preparedPlayer);
        List<String> consoleCommands = expandCommands(preparedConsole);
        if (playerCommands.isEmpty() && consoleCommands.isEmpty()) charge.status = Status.NO_COMMANDS;
        MenuDefinition nextMenu = target;
        if (!menu.isModern() && (target != null || button.isCloseOnClick())) {
            session.close();
            return session.result().thenApply(ignored -> dispatch(playerCommands, consoleCommands, nextMenu, charge, session, false));
        }
        if (charge.status == Status.NO_COMMANDS && nextMenu == null) {
            return done(charge.status);
        }

        // A retired or cancelled entity task cannot deliver the purchase (#50).
        var result = new CompletableFuture<Result>();
        submitCommands(player, () -> {
            // Let a command open its own dialog only after this screen has actually gone away.
            // An earlier Escape, interruption or replacement still cancels the purchase.
            if (menu.isModern() && button.isCloseOnClick() && nextMenu == null && session.isOpen()) {
                session.close();
                session.result().thenApply(outcome -> dispatch(playerCommands, consoleCommands, null, charge, session,
                        outcome instanceof UiResult.Closed<?> closed && closed.reason() == CloseReason.CLOSED_BY_CODE))
                        .whenComplete((value, error) -> {
                            if (error != null) result.completeExceptionally(error);
                            else result.complete(value);
                        });
            } else {
                result.complete(dispatch(playerCommands, consoleCommands, nextMenu, charge, session, false));
            }
        }).completion().whenComplete((ignored, failure) -> {
            Throwable cause = taskCause(failure);
            if (cause instanceof TaskRetiredException || cause instanceof CancellationException) {
                charge.refund(cause instanceof TaskRetiredException);
                result.complete(new Result(Status.CLOSED, null));
            } else if (cause != null) result.completeExceptionally(cause);
        });
        return result;
    }

    /** Every load creates new definitions, so an open menu whose file did not change is no longer current either. */
    private boolean isCurrent(MenuDefinition definition) {
        return menuService.getMenu(definition.getFileName()) == definition;
    }

    private static Throwable taskCause(Throwable failure) {
        return failure instanceof CompletionException && failure.getCause() != null
                ? failure.getCause() : failure;
    }

    private record CommandSubmission(CompletionStage<Void> completion) {}

    private CommandSubmission submitCommands(Player player, Runnable commands) {
        try {
            return new CommandSubmission(scheduler.entity(player).run(commands).completion());
        } catch (RejectedExecutionException unloaded) {
            // No handle was returned. Treat this like cancellation before the first command tick.
            return new CommandSubmission(CompletableFuture.failedStage(new CancellationException(unloaded.getMessage())));
        }
    }

    private static String priceText(double price) {
        String formatted = EconomyUtils.format(price);
        return formatted != null ? formatted : String.valueOf(price);
    }

    /** Returns the reason for a refusal, or null if the action can run. */
    private Text charge(Player player, double price) {
        if (!(price > 0)) return null;
        if (!EconomyUtils.isAvailable()) return Text.of(messages.key("menu.economy.unavailable"));
        if (!EconomyUtils.has(player, price))
            return Text.of(messages.key("menu.economy.insufficient"), Arg.string("price", formatPrice(price)));
        if (!EconomyUtils.withdraw(player, price)) return Text.of(messages.key("menu.economy.withdraw_failed"));
        messages.send(player, messages.key("menu.economy.charged"), Arg.string("price", formatPrice(price)));
        return null;
    }

    private static String formatPrice(double price) {
        try {
            return priceText(price);
        } catch (RuntimeException ignored) {
            return String.valueOf(price);
        }
    }

    /** A configured command. The text is final if the command's name needed its placeholders expanded. */
    private record ButtonCommand(String text, boolean expanded) {}

    /**
     * Expands only the commands whose name contains a placeholder, once, so that the checked command is the one
     * that runs. The others wait for the charge: a placeholder in the arguments may have effects of its own.
     */
    private List<ButtonCommand> prepareCommands(List<String> commands) {
        return commands == null ? List.of() : commands.stream().filter(Objects::nonNull).map(command -> {
            String name = label(command);
            boolean expand = name.contains("%") || name.contains("{");
            return new ButtonCommand(expand ? parsePlaceholders(viewer, command) : command, expand);
        }).toList();
    }

    /**
     * The names of the commands that the server does not have (UltiKits/UltiMenu#85). Paper matches the
     * name exactly, so do not use {@code CommandMap.getCommand}: it lower-cases the name and would miss a
     * command registered with capitals. A command that exists but refuses its sender is not missing.
     */
    private static List<String> missingCommands(List<ButtonCommand> player, List<ButtonCommand> console) {
        var known = Bukkit.getCommandMap().getKnownCommands();
        return Stream.concat(player.stream(), console.stream()).map(command -> label(command.text()))
                .filter(name -> !name.isEmpty() && !known.containsKey(name)).distinct().toList();
    }

    /** Leaves out blank entries: they are not commands. */
    private List<String> expandCommands(List<ButtonCommand> commands) {
        return commands.stream()
                .map(command -> command.expanded() ? command.text() : parsePlaceholders(viewer, command.text()))
                .filter(command -> !label(command).isEmpty()).toList();
    }

    private Result dispatch(List<String> playerCommands, List<String> consoleCommands, MenuDefinition nextMenu,
                            Charge charge, UiSession<Ack> session, boolean closedForCommand) {
        Player player = viewer;
        Result closed = new Result(Status.CLOSED, null);
        if (!player.isOnline() || menu.isModern() && (player.isDead() || !closedForCommand && !session.isOpen())) {
            charge.refund(false);
            return closed;
        }
        MenuActions previous = dispatching;
        dispatching = this;
        try {
            var inventory = menu.isModern() ? player.getOpenInventory().getTopInventory() : null;
            if (!runCommands(playerCommands, player::performCommand, charge)
                    || !runCommands(consoleCommands, command -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command), charge)) {
                return new Result(charge.status, null);
            }
            if (menu.isModern() && (!session.isOpen() || !player.isOnline() || player.isDead()
                    || !Objects.equals(inventory, player.getOpenInventory().getTopInventory()))) return closed;
            if (nextMenu != null) {
                if (!isCurrent(nextMenu)) {
                    messages.send(player, messages.key("menu.error.reloaded"));
                    return closed;
                }
                if (menu.isModern() || nextMenu.isModern()) {
                    if (!MenuAccess.allowOpen(messages, player, nextMenu)) return closed;
                }
                if (nextMenu.isModern()) {
                    if (menu.isModern()) return new Result(charge.status, nextMenu);
                    new ModernMenu(ui, messages, player, menuService, child(nextMenu)).show(nextMenu);
                } else {
                    new CustomMenuGui(ui, scheduler, messages, logger, player, nextMenu, menuService, clickCooldownMs, nanoTime).show();
                }
                return closed;
            }
            return new Result(charge.status, null);
        } finally {
            dispatching = previous;
        }
    }

    private boolean runCommands(List<String> commands, Predicate<String> execute, Charge charge) {
        for (String command : commands) {
            try {
                if (!execute.test(command)) {
                    // Not a refund: Paper returns false when the sender may not use the command, and a command
                    // that merely reports a failure may already have had effects. A paid button whose command
                    // does not exist was refused before the charge.
                    charge.commandUnsuccessful(label(command));
                }
            } catch (RuntimeException failure) {
                if (!(charge.price > 0)) {
                    throw failure;
                }
                charge.commandFailed(label(command));
                return false;
            }
        }
        return true;
    }

    /** The part of a command that is safe to log: the arguments, and Bukkit exceptions, can be private. */
    private static String label(String command) {
        return command.replaceAll("[\\p{javaWhitespace}\\p{Zs}]+", " ").trim().split(" ", 2)[0];
    }

    /** One withdrawal per click, with at most one refund attempt. */
    private final class Charge {
        private Status status = Status.SENT;
        private final UUID playerId;
        private final String playerName;
        private final String buttonId;
        private final double price;
        private final AtomicBoolean refundRequested = new AtomicBoolean();
        private final AtomicBoolean depositClaimed = new AtomicBoolean();
        private final Thread serverThread = Thread.currentThread();

        private Charge(Player player, ButtonDefinition button) {
            this.playerId = player.getUniqueId();
            this.playerName = player.getName();
            this.buttonId = button.getId();
            this.price = button.getPrice();
        }

        private void commandUnsuccessful(String label) {
            status = Status.UNSUCCESSFUL;
            logger.warn(LegacyConfigText.plain(messages.render(messages.key("menu.log.command_unsuccessful"),
                    Audience.empty(), Arg.string("menu", menu.getFileName()), Arg.string("button", buttonId),
                    Arg.string("player", playerName), Arg.string("command", label))));
        }

        private void commandFailed(String label) {
            if (!refundRequested.compareAndSet(false, true)) {
                return;
            }
            // Dispatch is already on the player's tick. Settle here so the player gets the actual outcome.
            boolean refunded;
            try {
                refunded = EconomyUtils.deposit(playerId, price);
            } catch (RuntimeException failure) {
                warn(failure, messages.key("menu.log.refund_error"), String.valueOf(price));
                refunded = false;
            }
            status = refunded ? Status.REFUNDED : Status.UNCERTAIN;
            var key = refunded ? messages.key("menu.log.command_refunded") : messages.key("menu.log.command_refund_failed");
            logger.warn(LegacyConfigText.plain(messages.render(key, Audience.empty(),
                    Arg.string("menu", menu.getFileName()), Arg.string("button", buttonId),
                    Arg.string("player", playerName), Arg.string("command", label),
                    Arg.string("price", String.valueOf(price)))));
            messages.send(viewer, refunded ? messages.key("menu.economy.command_failed")
                    : messages.key("menu.economy.refund_failed"));
        }

        /**
         * Vault can fire balance events during a deposit, so defer it past player removal.
         * Unload can reject the submission or cancel an accepted task before its global tick.
         */
        private void refund(boolean retiring) {
            if (!(price > 0) || !refundRequested.compareAndSet(false, true)) {
                return;
            }
            // Only the global tick establishes that player removal has finished. Cancellation
            // can arrive from another retirement callback after this method returns.
            try {
                scheduler.global().run(() -> deposit(false)).completion().whenComplete((ignored, failure) -> {
                    if (taskCause(failure) instanceof CancellationException) {
                        deposit(retiring);
                    }
                });
            } catch (RejectedExecutionException unloaded) {
                deposit(retiring);
            }
        }

        private void deposit(boolean removalUncertain) {
            // Claim before calling Vault. Even a throwing provider may already have credited the account.
            if (!depositClaimed.compareAndSet(false, true)) {
                return;
            }
            if (removalUncertain || Thread.currentThread() != serverThread) {
                logger.warn(text(messages.key("menu.log.refund_pending"), String.valueOf(price), null));
                return;
            }
            boolean deposited = false;
            try {
                if (!EconomyUtils.isAvailable()) {
                    logger.warn(text(messages.key("menu.log.refund_unavailable"), String.valueOf(price), null));
                    return;
                }
                deposited = EconomyUtils.deposit(playerId, price);
            } catch (RuntimeException failure) {
                warn(failure, messages.key("menu.log.refund_error"), String.valueOf(price));
                return;
            } finally {
                if (menu.isModern() && viewer.isOnline()) {
                    messages.send(viewer, deposited ? messages.key("menu.economy.cancelled_refunded")
                            : messages.key("menu.economy.cancelled_uncertain"));
                }
            }
            String amount;
            try {
                amount = priceText(price);
            } catch (RuntimeException failure) {
                warn(failure, deposited ? messages.key("menu.log.refund_unformatted")
                        : messages.key("menu.log.refund_failed"), String.valueOf(price));
                return;
            }
            var key = deposited ? messages.key("menu.log.refund_offline") : messages.key("menu.log.refund_failed");
            logger.warn(text(key, amount, null));
        }

        private void warn(RuntimeException failure, MessageKey key, String amount) {
            logger.warn(failure, text(key, amount, failure));
        }

        private String text(MessageKey key, String amount, Throwable failure) {
            return LegacyConfigText.plain(messages.render(key, Audience.empty(), Arg.string("price", amount),
                    Arg.string("player", playerName), Arg.string("menu", menu.getFileName()),
                    Arg.string("uuid", playerId.toString()),
                    Arg.string("error", String.valueOf(failure))));
        }
    }

    static String parsePlaceholders(Player player, String text) {
        if (text == null) {
            return "";
        }
        String result = text.replace("{player}", player.getName());
        try {
            return Objects.requireNonNullElse(me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, result), result);
        } catch (NoClassDefFoundError | ExceptionInInitializerError | Exception ignored) {
            return result;
        }
    }
}
