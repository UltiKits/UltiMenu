package com.ultikits.plugins.menu.gui;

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
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Ack;
import com.ultikits.ultitools.ui.ClickKind;
import com.ultikits.ultitools.ui.GridClick;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiService;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.LongSupplier;

public final class CustomMenuGui extends DeclarativeGui {
    private final MenuActions actions;
    private final Scheduler scheduler;
    private final MenuDefinition menu;
    private final LongSupplier nanoTime;
    /** Clicks whose grid action has not run yet, oldest first. */
    private final List<Arrival> arrivals = new ArrayList<>();
    // MONITOR: the grid queues the click's action at LOWEST, so the removal queued here runs after it.
    private final TempListener arrivalListener = TempListener.common(InventoryClickEvent.class)
            .priority(EventPriority.MONITOR).eventHandler(this::recordArrival).build();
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
                menu.displayTitle(messages, value -> MenuActions.parsePlaceholders(player, value)), menu.getSize() / 9);
        actions = new MenuActions(ui, scheduler, messages, logger, player, menu, menuService, clickCooldownMs, nanoTime);
        this.scheduler = scheduler;
        this.menu = menu;
        this.nanoTime = nanoTime;
    }

    /**
     * Opens the menu and times its clicks from their arrival until it closes. A menu opened by a button,
     * directly or through one of its commands, shares that button's cooldown (UltiKits/UltiMenu#79).
     */
    GridSession show() {
        actions.inheritCooldown();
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
            item.data(DataComponentTypes.CUSTOM_NAME, LegacyConfigText.itemText(MenuActions.parsePlaceholders(viewer(), button.getName())));
        }
        if (button.getLore() != null && !button.getLore().isEmpty()) {
            item.lore(button.getLore().stream()
                    .map(line -> LegacyConfigText.itemText(MenuActions.parsePlaceholders(viewer(), line))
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
        long arrived = arrivalTime(click);
        actions.click(button, click.session(), arrived, cooldownStart(click, arrived));
    }
}
