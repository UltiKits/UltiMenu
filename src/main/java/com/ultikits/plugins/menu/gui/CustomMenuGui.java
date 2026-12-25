package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.model.ButtonDefinition;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.abstracts.gui.declarative.engine.DeclarativeGui;
import com.ultikits.ultitools.abstracts.gui.declarative.core.BuildContext;
import com.ultikits.ultitools.abstracts.gui.declarative.core.Widget;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.Container;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.ItemDisplay;
import com.ultikits.ultitools.interfaces.TempListener;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.item.ItemSpec;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskRetiredException;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.MessageKey;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Ack;
import com.ultikits.ultitools.ui.ClickKind;
import com.ultikits.ultitools.ui.GridClick;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.utils.EconomyUtils;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.Iterator;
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

public final class CustomMenuGui extends DeclarativeGui {
    private final UiService ui;
    private final Scheduler scheduler;
    private final Messages messages;
    private final PluginLogger logger;
    private final MenuDefinition menu;
    private final MenuService menuService;
    private final int clickCooldownMs;
    private final LongSupplier nanoTime;
    /** Clicks whose grid action has not run yet, oldest first. */
    private final List<Arrival> arrivals = new ArrayList<>();
    // MONITOR: the grid queues the click's action at LOWEST, so the removal queued here runs after it.
    private final TempListener arrivalListener = TempListener.common(InventoryClickEvent.class)
            .priority(EventPriority.MONITOR).eventHandler(this::recordArrival).build();
    /** Shared with the menus this one opens: it can still accept a click before the next one shows. */
    private Cooldown cooldown = new Cooldown();
    /** The menu whose button is running its commands or opening its sub-menu now. Server thread only. */
    private static CustomMenuGui dispatching;

    private static final class Cooldown {
        private long lastClickTime;
    }

    private record Arrival(int slot, boolean left, long time) {
        private boolean matches(GridClick click) {
            return slot == click.slot().index() && left == (click.kind() == ClickKind.LEFT);
        }
    }

    CustomMenuGui(UiService ui, Scheduler scheduler, Messages messages, PluginLogger logger, Player player,
                  MenuDefinition menu, MenuService menuService, int clickCooldownMs) {
        this(ui, scheduler, messages, logger, player, menu, menuService, clickCooldownMs, System::nanoTime);
    }

    CustomMenuGui(UiService ui, Scheduler scheduler, Messages messages, PluginLogger logger, Player player,
                  MenuDefinition menu, MenuService menuService, int clickCooldownMs, LongSupplier nanoTime) {
        super(ui, scheduler, player, "custom_menu_" + menu.getFileName(),
                menu.displayTitle(messages, value -> parsePlaceholders(player, value)), menu.getSize() / 9);
        this.ui = ui;
        this.scheduler = scheduler;
        this.messages = messages;
        this.logger = logger;
        this.menu = menu;
        this.menuService = menuService;
        this.clickCooldownMs = clickCooldownMs;
        this.nanoTime = nanoTime;
    }

    /**
     * Opens the menu and times its clicks from their arrival until it closes. A menu opened by a button,
     * directly or through one of its commands, shares that button's cooldown (UltiKits/UltiMenu#79).
     */
    GridSession show() {
        CustomMenuGui opener = dispatching;
        if (opener != null && opener.viewer().getUniqueId().equals(viewer().getUniqueId())) {
            cooldown = opener.cooldown;
        }
        arrivalListener.register();
        try {
            return open();
        } catch (RuntimeException | Error failure) {
            arrivalListener.unregister();
            throw failure;
        }
    }

    @Override
    protected void onGuiClose(UiResult<Ack> result) {
        arrivalListener.unregister();
    }

    /**
     * The grid runs a button's action on a later tick, and {@link GridClick} does not say when the click
     * arrived. Reading the clock in the action rounds the time between two clicks to whole ticks, so a click
     * just after the cooldown could be ignored (UltiKits/UltiMenu#77). Take the time here instead.
     */
    private boolean recordArrival(InventoryClickEvent event) {
        int slot = event.getRawSlot();
        // The grid never runs an action for a double-click.
        if (slot >= 0 && slot < menu.getSize() && event.getClick() != ClickType.DOUBLE_CLICK
                && event.getWhoClicked().getUniqueId().equals(viewer().getUniqueId())) {
            Arrival arrival = new Arrival(slot, event.getClick() == ClickType.LEFT, nanoTime.getAsLong());
            arrivals.add(arrival);
            // The grid drops some clicks, such as a repeated left click. Do not leave theirs for a later click.
            scheduler.entity(viewer()).run(() -> arrivals.removeIf(pending -> pending == arrival));
        }
        return false;
    }

    private long arrivalTime(GridClick click) {
        for (Iterator<Arrival> pending = arrivals.iterator(); pending.hasNext(); ) {
            Arrival arrival = pending.next();
            if (arrival.matches(click)) {
                pending.remove();
                return arrival.time();
            }
        }
        return nanoTime.getAsLong();
    }

    /**
     * The grid drops repeated left clicks and does not say which one it ran. When several wait for the same
     * tick, start the cooldown from the last, so that it never ends early and lets a second charge through.
     */
    private long cooldownStart(GridClick click, long arrived) {
        long start = arrived;
        if (click.kind() == ClickKind.LEFT) {
            for (Arrival arrival : arrivals) {
                if (arrival.matches(click)) {
                    start = arrival.time();
                }
            }
        }
        return start;
    }

    @Override
    public Widget build(BuildContext context) {
        var root = Container.builder();
        if (menu.getButtons() != null) {
            for (ButtonDefinition button : menu.getButtons().values()) {
                if (button == null) {
                    continue;
                }
                int slot = button.getPosition();
                if (slot < 0 || slot >= menu.getSize()) {
                    continue;
                }
                root.child(ItemDisplay.builder(item(button)).slot(slot)
                        .onClick(click -> handleButtonClick(button, click)).build());
            }
        }
        return root.build();
    }

    private ItemSpec item(ButtonDefinition button) {
        var item = ItemSpec.builder(button.getItem());
        if (button.getName() != null && !button.getName().isEmpty()) {
            item.data(DataComponentTypes.CUSTOM_NAME, LegacyConfigText.itemText(parsePlaceholders(viewer(), button.getName())));
        }
        if (button.getLore() != null && !button.getLore().isEmpty()) {
            item.lore(button.getLore().stream()
                    .map(line -> LegacyConfigText.itemText(parsePlaceholders(viewer(), line))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.TRUE))
                    .map(Text::literal).toList());
        }
        if (button.getCustomModelData() > 0) {
            item.data(DataComponentTypes.CUSTOM_MODEL_DATA,
                    CustomModelData.customModelData().addFloat(button.getCustomModelData()).build());
        }
        return item.build();
    }

    private void handleButtonClick(ButtonDefinition button, GridClick click) {
        GridSession session = click.session();
        long arrived = arrivalTime(click);
        if (cooldown.lastClickTime != 0 && arrived - cooldown.lastClickTime < TimeUnit.MILLISECONDS.toNanos(clickCooldownMs)) {
            return;
        }
        cooldown.lastClickTime = cooldownStart(click, arrived);
        Player player = viewer();

        if (!isCurrent(menu)) {
            messages.send(player, messages.key("menu.error.reloaded"));
            session.close();
            return;
        }

        String permission = button.getPermission();
        if (permission != null && !permission.isEmpty() && !player.hasPermission(permission)) {
            messages.send(player, messages.key("menu.error.no_permission_button"));
            return;
        }

        MenuDefinition target = null;
        String openMenu = button.getOpenMenu();
        if (openMenu != null && !openMenu.isEmpty()) {
            target = menuService.getMenu(openMenu);
            if (target == null) {
                messages.send(player, messages.key("menu.error.not_found"), Arg.string("menu", openMenu));
                return;
            }
            if (!MenuAccess.allowOpen(messages, player, target)) {
                return;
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
                messages.send(player, messages.key("menu.error.button_unavailable"));
                return;
            }
        }

        if (!charge(player, button.getPrice())) {
            return;
        }
        Charge charge = new Charge(player, button);

        List<String> playerCommands = expandCommands(preparedPlayer);
        List<String> consoleCommands = expandCommands(preparedConsole);
        MenuDefinition nextMenu = target;
        if (target != null || button.isCloseOnClick()) {
            session.close();
            session.result().thenRun(() -> dispatch(playerCommands, consoleCommands, nextMenu, charge));
        } else if (!playerCommands.isEmpty() || !consoleCommands.isEmpty()) {
            // Commands run on the player's next tick, outside the click event. If that task never runs
            // (the player left and the entity task was retired, or this module was unloaded first), the
            // player has paid for nothing: give the price back (UltiKits/UltiMenu#50).
            submitCommands(player, () -> dispatch(playerCommands, consoleCommands, nextMenu, charge))
                    .completion().whenComplete((ignored, failure) -> {
                        Throwable cause = taskCause(failure);
                        if (cause instanceof TaskRetiredException || cause instanceof CancellationException) {
                            charge.refund(cause instanceof TaskRetiredException);
                        }
                    });
        }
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

    private boolean charge(Player player, double price) {
        if (!(price > 0)) {
            return true;
        }
        if (!EconomyUtils.isAvailable()) {
            messages.send(player, messages.key("menu.economy.unavailable"));
            return false;
        }
        if (!EconomyUtils.has(player, price)) {
            messages.send(player, messages.key("menu.economy.insufficient"), Arg.string("price", formatPrice(price)));
            return false;
        }
        if (!EconomyUtils.withdraw(player, price)) {
            messages.send(player, messages.key("menu.economy.withdraw_failed"));
            return false;
        }
        messages.send(player, messages.key("menu.economy.charged"), Arg.string("price", formatPrice(price)));
        return true;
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
            return new ButtonCommand(expand ? parsePlaceholders(viewer(), command) : command, expand);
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
                .map(command -> command.expanded() ? command.text() : parsePlaceholders(viewer(), command.text()))
                .filter(command -> !label(command).isEmpty()).toList();
    }

    private void dispatch(List<String> playerCommands, List<String> consoleCommands, MenuDefinition nextMenu,
                          Charge charge) {
        Player player = viewer();
        if (!player.isOnline()) {
            charge.refund(false);
            return;
        }
        dispatching = this;
        try {
            if (!runCommands(playerCommands, player::performCommand, charge)
                    || !runCommands(consoleCommands, command -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command), charge)) {
                return;
            }
            if (nextMenu != null) {
                // The menus may have been reloaded since the click, even by one of its commands.
                if (!isCurrent(nextMenu)) {
                    messages.send(player, messages.key("menu.error.reloaded"));
                    return;
                }
                new CustomMenuGui(ui, scheduler, messages, logger, player, nextMenu, menuService, clickCooldownMs, nanoTime).show();
            }
        } finally {
            dispatching = null;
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
            var key = refunded ? messages.key("menu.log.command_refunded") : messages.key("menu.log.command_refund_failed");
            logger.warn(LegacyConfigText.plain(messages.render(key, Audience.empty(),
                    Arg.string("menu", menu.getFileName()), Arg.string("button", buttonId),
                    Arg.string("player", playerName), Arg.string("command", label),
                    Arg.string("price", String.valueOf(price)))));
            messages.send(viewer(), refunded ? messages.key("menu.economy.command_failed")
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
            boolean deposited;
            try {
                if (!EconomyUtils.isAvailable()) {
                    logger.warn(text(messages.key("menu.log.refund_unavailable"), String.valueOf(price), null));
                    return;
                }
                deposited = EconomyUtils.deposit(playerId, price);
            } catch (RuntimeException failure) {
                warn(failure, messages.key("menu.log.refund_error"), String.valueOf(price));
                return;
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

    private static String parsePlaceholders(Player player, String text) {
        if (text == null) {
            return "";
        }
        String result = text.replace("{player}", player.getName());
        try {
            return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, result);
        } catch (NoClassDefFoundError | ExceptionInInitializerError | Exception ignored) {
            return result;
        }
    }
}
