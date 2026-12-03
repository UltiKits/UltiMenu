package com.ultikits.plugins.menu.services;

import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.ultitools.interfaces.BaseService;

import org.jetbrains.annotations.Nullable;
import java.util.Collection;
import java.util.List;

/**
 * Service for managing custom menus.
 */
public interface MenuService extends BaseService {
    /**
     * Load all menu definitions from configuration files.
     */
    void loadMenus();

    /**
     * Reload all menu configurations.
     */
    void reload();

    /**
     * Get a menu definition by name.
     *
     * @param name menu name (case-insensitive)
     * @return menu definition or null if not found
     */
    @Nullable
    MenuDefinition getMenu(String name);

    /**
     * Get all loaded menu definitions.
     *
     * @return collection of all menus
     */
    Collection<MenuDefinition> getAllMenus();

    /**
     * Get all menu names.
     *
     * @return list of menu names
     */
    List<String> getMenuNames();
}
