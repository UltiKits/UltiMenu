package com.ultikits.plugins.menu.listener;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.gui.MenuScreens;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * Listener for menu item binding events.
 * <p>
 * Listens for player right-click interactions with items that are bound to custom menus.
 * When a player right-clicks with an item matching a menu's bind configuration,
 * the corresponding menu GUI is opened.
 * </p>
 *
 * @author wisdomme
 * @since 1.0.0
 */
@EventListener
public class ItemBindListener implements Listener {

    private final Messages messages;
    private final MenuService menuService;
    private final MenuScreens screens;

    public ItemBindListener(Messages messages, MenuService menuService, MenuScreens screens) {
        this.messages = messages;
        this.menuService = menuService;
        this.screens = screens;
    }

    /**
     * Handles player interact events for menu item bindings.
     *
     * @param event the player interact event
     */
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        // Only handle right-click actions
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();

        // Check main hand item first, then off-hand item
        ItemStack mainHandItem = player.getInventory().getItemInMainHand();
        ItemStack offHandItem = player.getInventory().getItemInOffHand();

        // Try main hand first
        if (mainHandItem != null && mainHandItem.getType() != Material.AIR) {
            if (tryOpenMenuForItem(player, mainHandItem, event)) {
                return;
            }
        }

        // Try off-hand if main hand didn't match
        if (offHandItem != null && offHandItem.getType() != Material.AIR) {
            tryOpenMenuForItem(player, offHandItem, event);
        }
    }

    /**
     * Attempts to find and open a menu matching the given item.
     *
     * @param player the player
     * @param item   the item to check
     * @param event  the interaction event
     * @return true if a matching binding handled the interaction
     */
    private boolean tryOpenMenuForItem(Player player, ItemStack item, PlayerInteractEvent event) {
        Material itemType = item.getType();
        ItemMeta meta = item.getItemMeta();

        // Search all menus for a match
        for (MenuDefinition menu : menuService.getAllMenus()) {
            // Check if bind item matches
            if (menu.getBindItem() == null || menu.getBindItem() != itemType) {
                continue;
            }

            // Check bind name if specified
            if (menu.getBindName() != null && !menu.getBindName().isEmpty()) {
                if (meta == null || !meta.hasDisplayName()) {
                    continue;
                }

                String itemDisplayName = normalizeText(LegacyConfigText.plain(meta.customName()));
                String expectedName = normalizeText(menu.getBindName());

                if (!itemDisplayName.equals(expectedName)) {
                    continue;
                }
            }

            // Check bind lore if specified
            if (menu.getBindLore() != null && !menu.getBindLore().isEmpty()) {
                if (meta == null || !meta.hasLore()) {
                    continue;
                }

                List<Component> lore = meta.lore();
                String expectedLore = normalizeText(menu.getBindLore());
                boolean loreMatches = false;

                for (Component loreLine : lore) {
                    if (normalizeText(LegacyConfigText.plain(loreLine)).contains(expectedLore)) {
                        loreMatches = true;
                        break;
                    }
                }

                if (!loreMatches) {
                    continue;
                }
            }

            // Found a matching menu
            event.setCancelled(true);

            // Check access through the module's one menu-access rule: the base node plus the
            // menu's own permission key, exactly as the command path requires them. This path
            // used to consult the menu's key alone, so a menu that set no key at all opened for
            // a player holding nothing (UltiKits/UltiMenu#14).
            if (!MenuAccess.allowOpen(messages, player, menu)) {
                return true;
            }

            screens.open(player, menu, menuService);
            return true;
        }

        return false;
    }

    /**
     * Normalizes text by translating color codes and stripping colors for comparison.
     *
     * @param text the text to normalize
     * @return the normalized text
     */
    private String normalizeText(String text) {
        if (text == null) {
            return "";
        }
        return LegacyConfigText.plain(LegacyComponentSerializer.legacySection().deserialize(
                LegacyConfigText.plain(LegacyConfigText.text(text))));
    }
}
