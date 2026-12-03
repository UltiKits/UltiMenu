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
import com.ultikits.ultitools.item.ItemSpec;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.CloseReason;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.utils.EconomyUtils;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public final class CustomMenuGui extends DeclarativeGui {
    private final UiService ui;
    private final Scheduler scheduler;
    private final Messages messages;
    private final MenuDefinition menu;
    private final MenuService menuService;
    private final int clickCooldownMs;
    private final LongSupplier nanoTime;
    private long lastClickTime;

    CustomMenuGui(UiService ui, Scheduler scheduler, Messages messages, Player player, MenuDefinition menu,
                  MenuService menuService, int clickCooldownMs) {
        this(ui, scheduler, messages, player, menu, menuService, clickCooldownMs, System::nanoTime);
    }

    CustomMenuGui(UiService ui, Scheduler scheduler, Messages messages, Player player, MenuDefinition menu,
                  MenuService menuService, int clickCooldownMs, LongSupplier nanoTime) {
        super(ui, scheduler, player, "custom_menu_" + menu.getFileName(),
                menu.displayTitle(messages, value -> parsePlaceholders(player, value)), menu.getSize() / 9);
        this.ui = ui;
        this.scheduler = scheduler;
        this.messages = messages;
        this.menu = menu;
        this.menuService = menuService;
        this.clickCooldownMs = clickCooldownMs;
        this.nanoTime = nanoTime;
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
                    throw new IndexOutOfBoundsException("Button slot " + slot + " outside menu size " + menu.getSize());
                }
                root.child(ItemDisplay.builder(item(button)).slot(slot)
                        .onClick(click -> handleButtonClick(button, click.session())).build());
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

    private void handleButtonClick(ButtonDefinition button, GridSession session) {
        long now = nanoTime.getAsLong();
        if (lastClickTime != 0 && now - lastClickTime < TimeUnit.MILLISECONDS.toNanos(clickCooldownMs)) {
            return;
        }
        lastClickTime = now;
        Player player = viewer();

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

        if (!charge(player, button.getPrice())) {
            return;
        }

        List<String> playerCommands = expandCommands(button.getPlayerCommands());
        List<String> consoleCommands = expandCommands(button.getConsoleCommands());
        MenuDefinition nextMenu = target;
        if (target != null || button.isCloseOnClick()) {
            session.close();
            session.result().thenAccept(result -> {
                if (result instanceof UiResult.Closed<?> closed && closed.reason() == CloseReason.CLOSED_BY_CODE) {
                    dispatch(playerCommands, consoleCommands, nextMenu);
                }
            });
        } else if (!playerCommands.isEmpty() || !consoleCommands.isEmpty()) {
            scheduler.entity(player).run(() -> dispatch(playerCommands, consoleCommands, nextMenu));
        }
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
            messages.send(player, messages.key("menu.economy.insufficient"), Arg.string("price", EconomyUtils.format(price)));
            return false;
        }
        if (!EconomyUtils.withdraw(player, price)) {
            messages.send(player, messages.key("menu.economy.withdraw_failed"));
            return false;
        }
        messages.send(player, messages.key("menu.economy.charged"), Arg.string("price", EconomyUtils.format(price)));
        return true;
    }

    private List<String> expandCommands(List<String> commands) {
        return commands == null ? List.of() : commands.stream().map(command -> parsePlaceholders(viewer(), command)).toList();
    }

    private void dispatch(List<String> playerCommands, List<String> consoleCommands, MenuDefinition nextMenu) {
        Player player = viewer();
        playerCommands.forEach(player::performCommand);
        consoleCommands.forEach(command -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
        if (nextMenu != null) {
            new CustomMenuGui(ui, scheduler, messages, player, nextMenu, menuService, clickCooldownMs, nanoTime).open();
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
