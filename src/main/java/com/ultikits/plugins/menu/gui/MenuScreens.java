package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.config.MenuConfig;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Component;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.UiService;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

@Component
public class MenuScreens {
    private final UltiToolsPlugin plugin;
    private final UiService ui;
    private final Scheduler scheduler;
    private final Messages messages;

    public MenuScreens(UltiToolsPlugin plugin, UiService ui, Scheduler scheduler, Messages messages) {
        this.plugin = plugin;
        this.ui = ui;
        this.scheduler = scheduler;
        this.messages = messages;
    }

    /** Returns the grid handle for a chest. Dialog sessions are owned by the page. */
    @Nullable
    public GridSession open(Player player, MenuDefinition menu, MenuService menuService) {
        MenuConfig config = plugin.getConfig(MenuConfig.class);
        int cooldown = config == null ? 200 : config.getClickCooldownMs();
        if (menu.isModern()) {
            var actions = new MenuActions(ui, scheduler, messages, plugin.getLogger(), player, menu, menuService,
                    cooldown, System::nanoTime);
            actions.inheritCooldown();
            new ModernMenu(ui, messages, player, menuService, actions).show(menu);
            return null; // Only a chest has a GridSession.
        }
        return new CustomMenuGui(ui, scheduler, messages, plugin.getLogger(), player, menu, menuService, cooldown).show();
    }
}
