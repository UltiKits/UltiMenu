package com.ultikits.plugins.menu.services;

import com.ultikits.plugins.menu.gui.MenuScreens;
import com.ultikits.plugins.menu.model.ButtonDefinition;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.LocaleResolver;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import com.ultikits.ultitools.annotations.Service;

import org.jetbrains.annotations.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.*;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;

/**
 * Implementation of MenuService.
 */
@Service
public class MenuServiceImpl implements MenuService {
    private final UltiToolsPlugin plugin;
    private final PluginLogger logger;
    private final Messages messages;
    private final LocaleResolver localeResolver;
    private final Map<String, MenuDefinition> menus = new HashMap<>();
    private final MenuCommandRegistry menuCommands;

    /**
     * The per-menu key removed by UltiKits/UltiMenu#12; see {@link #warnIfRemovedKeysPresent}.
     */
    private static final String REMOVED_COMMAND_KEY = "command";

    /** The example menu copied when the jar ships none for the server's language. */
    private static final String ENGLISH = "menus/en/";

    public MenuServiceImpl(UltiToolsPlugin plugin, Messages messages, LocaleResolver localeResolver, MenuScreens screens) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.messages = messages;
        this.localeResolver = localeResolver;
        this.menuCommands = new MenuCommandRegistry(plugin, messages, this, screens);
        loadMenus();
    }

    @Override
    public void loadMenus() {
        menus.clear();
        Map<String, MenuDefinition> loadedByFile = new TreeMap<>();

        File menusFolder = new File(plugin.getResourceFolderPath(), "menus");
        if (!menusFolder.exists()) {
            menusFolder.mkdirs();
            copyExampleMenu(menusFolder, "example.yml");
            copyExampleMenu(menusFolder, "quick.yml");
        }

        File[] files = menusFolder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null || files.length == 0) {
            logger.warn(serverText("menu.log.no_files"));
            menuCommands.replace(loadedByFile);
            return;
        }

        int loadedCount = 0;
        for (File file : files) {
            try {
                MenuDefinition menu = parseMenuFile(file);
                if (menu != null) {
                    String menuName = file.getName().replace(".yml", "").toLowerCase();
                    menu.setFileName(menuName);
                    menus.put(menuName, menu);
                    loadedByFile.put(file.getName(), menu);
                    logger.info(serverText("menu.log.loaded", Arg.string("menu", menuName)));
                    loadedCount++;
                }
            } catch (StackOverflowError nested) {
                // Bukkit itself cannot read a block that contains itself. Skip the file, not every menu.
                logger.warn(serverText("menu.log.load_too_deep", Arg.string("file", file.getName())));
            } catch (Exception e) {
                logger.warn(serverText("menu.log.load_failed", Arg.string("file", file.getName()), Arg.string("reason", String.valueOf(e.getMessage()))));
            }
        }

        menuCommands.replace(loadedByFile);
        logger.info(serverText("menu.log.loaded_count", Arg.number("count", loadedCount)));
    }

    /** Removes only this service's command instances when the framework unloads its container. */
    @com.ultikits.ultitools.annotations.PreDestroy
    public void unregisterMenuCommands() {
        menuCommands.close();
    }

    @Override
    public void reload() {
        loadMenus();
    }

    @Nullable
    @Override
    public MenuDefinition getMenu(String name) {
        return menus.get(name.toLowerCase());
    }

    @Override
    public Collection<MenuDefinition> getAllMenus() {
        return Collections.unmodifiableCollection(menus.values());
    }

    @Override
    public List<String> getMenuNames() {
        return new ArrayList<>(menus.keySet());
    }

    @Override
    public String getName() {
        return serverText("menu.service.name");
    }

    @Override
    public String getResourceFolderName() {
        return "menu";
    }

    @Override
    public String getAuthor() {
        return "wisdomme";
    }

    @Override
    public int getVersion() {
        return 1;
    }

    /**
     * Copies the example menu into a menus folder this start just created - the jar's example for the
     * console's language. A regional language such as {@code zh-CN} falls back to its base language and
     * then to English, as the module's messages do (UltiKits/UltiMenu#83).
     * One example per language follows the maintainer's decision of 2026-09-25 for the example kit (UltiKits/UltiKits#33), applied here: the single shipped file was
     * English under {@code language: zh} (UltiKits/UltiMenu#26). A folder that already exists is never
     * touched, so existing installs keep the menus they have.
     */
    private void copyExampleMenu(File folder, String name) {
        ClassLoader loader = MenuServiceImpl.class.getClassLoader();
        Locale locale = localeResolver.resolve(Audience.empty());
        String resource = ENGLISH + name;
        for (String language : new String[] {locale.toLanguageTag(), locale.getLanguage()}) {
            String localized = "menus/" + language + "/" + name;
            if (loader.getResource(localized) != null) {
                resource = localized;
                break;
            }
        }
        try (InputStream is = loader.getResourceAsStream(resource)) {
            File exampleFile = new File(folder, name);
            if (is != null && !exampleFile.exists()) {
                Files.copy(is, exampleFile.toPath());
            }
        } catch (IOException e) {
            logger.warn(serverText("menu.log.copy_example_failed", Arg.string("reason", String.valueOf(e.getMessage()))));
        }
    }

    /**
     * Parse a menu definition from YAML file.
     *
     * @param file the YAML file
     * @return parsed MenuDefinition or null if invalid
     */
    @Nullable
    private MenuDefinition parseMenuFile(File file) throws IOException, InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.load(file);
        // Before any validation, so a file that then fails to load is still reported.
        warnIfRemovedKeysPresent(config, file);

        // Validate size
        boolean modern = "modern".equals(config.get("style"));
        if (!modern && !isEmpty(config.get("style"))) invalid(file, config, "style");
        int size = modern ? 27 : config.getInt("size", 27);
        if (size < 9 || size > 54 || size % 9 != 0) {
            logger.warn(serverText("menu.log.invalid_size", Arg.number("size", size), Arg.string("file", file.getName())));
            return null;
        }

        Object rawSize = config.get("size");
        if (!modern && rawSize != null && !(rawSize instanceof Number)) {
            logger.warn(serverText("menu.log.invalid_size_type", Arg.string("value", written(rawSize)),
                    Arg.string("file", file.getName()), Arg.number("size", size), Arg.number("max", size - 1)));
        }

        MenuDefinition menu = new MenuDefinition();
        menu.setModern(modern);
        menu.setSize(size);
        menu.setTitle(text(config, "title", null, file.getName()));
        menu.setPermission(text(config, "permission", null, file.getName()));
        Object command = config.get("open-command");
        if (command != null && !"".equals(command)) {
            if (command instanceof String && ((String) command).matches("[a-zA-Z][a-zA-Z0-9_-]{0,31}")) {
                menu.setOpenCommand(((String) command).toLowerCase(Locale.ROOT));
            } else {
                logger.warn(serverText("menu.log.invalid_open_command", Arg.string("file", file.getName())));
            }
        }

        // Parse bind-item
        String bindItemStr = config.getString("bind-item");
        if (bindItemStr != null) {
            Material bindMaterial = Material.matchMaterial(bindItemStr);
            if (bindMaterial == null || bindMaterial.isAir() || !bindMaterial.isItem()) {
                logger.warn(serverText(bindMaterial == null ? "menu.log.bind_unknown_material" : "menu.log.bind_not_item",
                        Arg.string("file", file.getName()), Arg.string("material", bindItemStr)));
            } else {
                menu.setBindItem(bindMaterial);
            }
        }

        menu.setBindName(text(config, "bind-name", null, file.getName()));
        menu.setBindLore(text(config, "bind-lore", null, file.getName()));

        // Keep the legacy slot collision order for chest files.
        if (!modern) menu.setButtons(new HashMap<>());
        readButtons(file, config, menu, "");
        if (!modern) return menu;

        unknown(file, config, "style", "title", "size", "subtitle", "info", "scene", "theme", "text",
                "bind-item", "bind-name", "bind-lore", "permission", "command", "open-command", "buttons", "sections");
        menu.setSubtitle(option(file, config, "subtitle", "", ".*"));
        menu.setInfo(option(file, config, "info", "", ".*"));
        menu.setTheme(option(file, config, "theme", "snow", "snow|apricot|blossom|mint|#[a-fA-F0-9]{6}"));
        menu.setScene(option(file, config, "scene", "lift", "lift|grove|harbor|none"));
        var sections = config.getConfigurationSection("sections");
        if (sections != null) {
            for (String id : sections.getKeys(false)) {
                var group = sections.getConfigurationSection(id);
                if (group == null || id.isBlank()) {
                    invalid(file, sections, id);
                    continue;
                }
                unknown(file, group, "title", "buttons");
                menu.getSections().put(id, option(file, group, "title", "", ".*"));
                readButtons(file, group, menu, id);
            }
        } else if (config.contains("sections")) invalid(file, config, "sections");
        if (config.contains("text")) {
            if (config.get("text") instanceof String body && menu.getButtons().isEmpty()) menu.setText(body);
            else invalid(file, config, "text");
        }
        return menu;
    }

    private void invalid(File file, ConfigurationSection section, String key) {
        String path = section.getCurrentPath();
        logger.warn(serverText("menu.log.ignored", Arg.string("file", file.getName()),
                Arg.string("key", path == null || path.isEmpty() ? key : path + "." + key)));
    }

    private void unknown(File file, ConfigurationSection section, String... known) {
        Set<String> allowed = Set.of(known);
        for (String key : section.getKeys(false)) {
            if (!allowed.contains(key)) invalid(file, section, key);
        }
    }

    private String option(File file, ConfigurationSection section, String key, String fallback, String pattern) {
        Object raw = section.get(key);
        if (raw instanceof String value && value.matches(pattern)) return value;
        if (raw != null) invalid(file, section, key);
        return fallback;
    }

    private void readButtons(File file, ConfigurationSection group, MenuDefinition menu, String section) {
        var buttons = group.getConfigurationSection("buttons");
        if (buttons == null) {
            Object raw = group.get("buttons");
            if (menu.isModern() && raw != null) invalid(file, group, "buttons");
            else if (!isEmpty(raw)) logger.warn(serverText("menu.log.invalid_buttons",
                    Arg.string("value", written(raw)), Arg.string("file", file.getName())));
            return;
        }
        for (String key : buttons.getKeys(false)) {
            String id = section.isEmpty() ? key : section + "." + key;
            var data = buttons.getConfigurationSection(key);
            if (data == null) {
                logger.warn(serverText("menu.log.invalid_button", Arg.string("button", id),
                        Arg.string("file", file.getName()), Arg.string("value", written(buttons.get(key)))));
                continue;
            }
            if (menu.isModern()) {
                unknown(file, data, "item", "name", "position", "lore", "custom-model-data", "featured", "price",
                        "open-menu", "close-on-click", "permission", "player-commands", "console-commands");
                if (data.contains("featured") && !data.isBoolean("featured")) invalid(file, data, "featured");
            }
            var button = parseButton(data, id, file.getName(), menu);
            if (button != null) {
                button.setSection(section);
                button.setFeatured(menu.isModern() && data.getBoolean("featured"));
                menu.getButtons().put(id, button);
            }
        }
    }

    /**
     * Warns about a top-level key this module used to parse from a menu definition file and no
     * longer reads, when the operator's file still carries it.
     *
     * <p>Menu definition files are operator-authored: every {@code .yml} file directly inside this
     * module's {@code menus/} folder is its own menu, named by the operator. So there is no single
     * file to check once. The check runs on exactly the files {@link #loadMenus()} parses, at the
     * moment each is parsed &mdash; on every start and every {@code /menu reload} &mdash; and each
     * line names the file it was found in. It runs before validation, so a file that then fails to
     * load is reported too.
     *
     * <p>{@code command} was parsed and stored and read by nothing: no command was ever registered
     * from it (UltiKits/UltiMenu#12). Only the top-level key is reported, because only the
     * top-level key was ever read; a {@code command} key nested under a button is not this key.
     * A key written with no value or a YAML null ({@code command:}, {@code command: null},
     * {@code command: ~}) is not seen, because Bukkit's YAML loader drops such a key; it had
     * nothing to lose either, since it always read back exactly as an absent key.
     *
     * @param config the file as parsed
     * @param file   the file it was parsed from, named in the warning
     */
    private void warnIfRemovedKeysPresent(YamlConfiguration config, File file) {
        if (config.contains(REMOVED_COMMAND_KEY)) {
            logger.warn(serverText("menu.log.removed_command_key", Arg.string("key", REMOVED_COMMAND_KEY), Arg.string("file", file.getPath())));
        }
    }

    /**
     * Parse a button definition from configuration section.
     *
     * @param section the configuration section
     * @param buttonId the button ID
     * @param fileName the source file name (for logging)
     * @param menu the owning menu
     * @return parsed ButtonDefinition or null if invalid
     */
    @Nullable
    private ButtonDefinition parseButton(ConfigurationSection section, String buttonId, String fileName, MenuDefinition menu) {
        int size = menu.getSize();
        if (section == null) {
            return null;
        }

        // Parse item material (required)
        String itemStr = section.getString("item");
        if (itemStr == null) {
            logger.warn(serverText("menu.log.button_no_item", Arg.string("button", buttonId), Arg.string("file", fileName)));
            return null;
        }

        Material material = Material.matchMaterial(itemStr);
        if (material == null || material.isAir() || !material.isItem()) {
            logger.warn(serverText(material == null ? "menu.log.button_invalid_material" : "menu.log.button_not_item",
                    Arg.string("button", buttonId), Arg.string("file", fileName), Arg.string("material", itemStr)));
            return null;
        }

        Object rawPosition = menu.isModern() ? 0 : section.get("position", 0);
        if (!(rawPosition instanceof Integer position) || position < 0 || position >= size) {
            logger.warn(serverText("menu.log.invalid_position", Arg.string("button", buttonId),
                    Arg.string("file", fileName), Arg.string("position", written(rawPosition)),
                    Arg.number("max", size - 1)));
            return null;
        }

        // getDouble would read anything that is not a number as 0 and make the button free.
        Object rawPrice = section.get("price", 0);
        if (!(rawPrice instanceof Number price) || !Double.isFinite(price.doubleValue())) {
            logger.warn(serverText("menu.log.invalid_price", Arg.string("button", buttonId),
                    Arg.string("file", fileName), Arg.string("price", written(rawPrice))));
            return null;
        }

        List<String> playerCommands = parseCommands(section, "player-commands", buttonId, fileName);
        List<String> consoleCommands = parseCommands(section, "console-commands", buttonId, fileName);
        if (playerCommands == null || consoleCommands == null) {
            return null;
        }

        // The typed getters below return the default for a value of another type, such as a quoted number,
        // without a word. Keep that default, but say so (UltiKits/UltiMenu#91).
        Object rawClose = section.get("close-on-click");
        if (rawClose != null && !(rawClose instanceof Boolean)) {
            logger.warn(serverText("menu.log.invalid_close_on_click", ignored(rawClose, buttonId, fileName)));
        }
        Object rawModel = section.get("custom-model-data");
        if (rawModel != null && !(rawModel instanceof Number)) {
            logger.warn(serverText("menu.log.invalid_custom_model_data", ignored(rawModel, buttonId, fileName)));
        }
        for (Object line : ignoredLore(section.get("lore"))) {
            logger.warn(serverText("menu.log.invalid_lore", ignored(line, buttonId, fileName)));
        }

        ButtonDefinition button = new ButtonDefinition();
        button.setId(buttonId);
        button.setItem(material);
        button.setPosition(position);
        button.setName(text(section, "name", buttonId, fileName));
        button.setLore(section.getStringList("lore"));
        button.setPlayerCommands(playerCommands);
        button.setConsoleCommands(consoleCommands);
        button.setPrice(price.doubleValue());
        button.setOpenMenu(text(section, "open-menu", buttonId, fileName));
        button.setCloseOnClick(section.getBoolean("close-on-click", true));
        button.setPermission(text(section, "permission", buttonId, fileName));
        button.setCustomModelData(section.getInt("custom-model-data", 0));

        return button;
    }

    private static Arg[] ignored(Object value, String buttonId, String fileName) {
        return new Arg[] {Arg.string("value", written(value)), Arg.string("button", buttonId), Arg.string("file", fileName)};
    }

    /**
     * Reads one line of text. {@code getString} turns any value into text without a word, so report a list, a block
     * or a date. The converted text is still used: reading it as unset would open a restricted menu or button to
     * everyone, or let any item of the bound type open the menu (UltiKits/UltiMenu#98).
     */
    @Nullable
    private String text(ConfigurationSection section, String key, @Nullable String buttonId, String fileName) {
        Object raw = section.get(key);
        if (raw == null || isPlainText(raw)) {
            return section.getString(key);
        }
        if (buttonId == null) {
            logger.warn(serverText("menu.log.invalid_text", Arg.string("key", key),
                    Arg.string("value", written(raw)), Arg.string("file", fileName)));
        } else {
            logger.warn(serverText("menu.log.invalid_button_text", Arg.string("key", key),
                    Arg.string("value", written(raw)), Arg.string("button", buttonId), Arg.string("file", fileName)));
        }
        return written(raw);
    }

    private static boolean isPlainText(Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean;
    }

    /** What {@code getStringList} drops: a value that is not a list, or the entries that are not plain text. */
    private static List<?> ignoredLore(Object raw) {
        if (raw instanceof List<?> lines) {
            return lines.stream().filter(line -> line != null && !isPlainText(line)).toList();
        }
        return isEmpty(raw) ? List.of() : List.of(raw);
    }

    private static boolean isEmpty(Object value) {
        return value == null || value instanceof String text && text.isBlank()
                || value instanceof List<?> list && list.isEmpty();
    }

    /**
     * Reads a list of commands, or one line of text as a single command. {@code getStringList} drops what it
     * cannot read without a word, so the button would charge and run nothing (UltiKits/UltiMenu#90).
     *
     * @return the commands, or null if the value was reported as unusable
     */
    @Nullable
    private List<String> parseCommands(ConfigurationSection section, String key, String buttonId, String fileName) {
        Object raw = section.get(key);
        if (raw == null || raw instanceof String blank && blank.isBlank()) {
            return List.of();
        }
        if (raw instanceof String line && line.strip().lines().count() == 1) {
            return List.of(line);
        }
        List<String> commands = section.getStringList(key);
        if (raw instanceof List<?> list && commands.size() == list.stream().filter(Objects::nonNull).count()) {
            return commands;
        }
        logger.warn(serverText("menu.log.invalid_commands", Arg.string("button", buttonId),
                Arg.string("file", fileName), Arg.string("key", key)));
        return null;
    }

    /** Shows text in quotes, so that {@code "11"} can be told from {@code 11} (UltiKits/UltiMenu#86). */
    private static String written(Object value) {
        try {
            if (value instanceof ConfigurationSection section) {
                return contents(section).toString();
            }
            return value instanceof String ? "\"" + value + "\"" : String.valueOf(value);
        } catch (StackOverflowError selfContaining) {
            // A YAML alias can make a list contain itself.
            return "...";
        }
    }

    /** A section shows its path, not its values, when it is turned into text. */
    private static Map<String, Object> contents(ConfigurationSection section) {
        Map<String, Object> values = section.getValues(false);
        values.replaceAll((key, value) -> value instanceof ConfigurationSection inner ? contents(inner) : value);
        return values;
    }

    private String serverText(String key, Arg... args) {
        return LegacyConfigText.plain(messages.render(messages.key(key), Audience.empty(), args));
    }
}
