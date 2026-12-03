package com.ultikits.plugins.menu.commands;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.gui.MenuScreens;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.CmdExecutor;
import com.ultikits.ultitools.annotations.command.CmdMapping;
import com.ultikits.ultitools.annotations.command.CmdParam;
import com.ultikits.ultitools.annotations.command.CmdSender;
import com.ultikits.ultitools.annotations.command.CmdTarget;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.MessageKey;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;

/**
 * Menu command executor for UltiMenu.
 */
@CmdExecutor(
        permission = "ultikits.menu.use",
        description = "menu.command.description",
        alias = {"menu"}
)
@CmdTarget(CmdTarget.CmdTargetType.BOTH)
public class MenuCommands extends BaseCommandExecutor {

    private final Messages messages;
    private final MenuService menuService;
    private final MenuScreens screens;

    public MenuCommands(Messages messages, MenuService menuService, MenuScreens screens) {
        this.messages = messages;
        this.menuService = menuService;
        this.screens = screens;
    }

    /** Shorthand to open a menu directly. */
    @CmdMapping(format = "<name>")
    public void onQuickOpen(
            @CmdSender CommandSender sender,
            @CmdParam(value = "name", suggest = "suggestMenuNames") String name
    ) {
        // Prevent conflict with list/reload subcommands
        if ("list".equalsIgnoreCase(name) || "reload".equalsIgnoreCase(name)
                || "open".equalsIgnoreCase(name) || "help".equalsIgnoreCase(name)) {
            return;
        }
        if (!(sender instanceof Player)) {
            messages.send(sender, messages.key("menu.error.player_only"));
            return;
        }
        openMenuByName((Player) sender, name);
    }

    /**
     * Explicitly open a menu
     */
    @CmdMapping(format = "open <name>")
    public void onOpen(
            @CmdSender CommandSender sender,
            @CmdParam(value = "name", suggest = "suggestMenuNames") String name
    ) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, MessageKey.of(MessageKey.FRAMEWORK_NAMESPACE, "command.error.player_only"));
            return;
        }
        openMenuByName(player, name);
    }

    /**
     * List all available menus
     */
    @CmdMapping(format = "list")
    public void onList(@CmdSender CommandSender sender) {
        Collection<MenuDefinition> menus = menuService.getAllMenus();

        if (menus.isEmpty()) {
            messages.send(sender, messages.key("menu.list.empty"));
            return;
        }

        messages.send(sender, messages.key("menu.list.header"));
        for (MenuDefinition menu : menus) {
            messages.send(sender, messages.key("menu.list.entry"), Arg.string("menu", menu.getFileName()),
                    Arg.text("title", menu.displayTitle(messages, value -> value)));
        }
    }

    /**
     * Reload all menu configurations
     */
    @CmdMapping(format = "reload")
    public void onReload(@CmdSender CommandSender sender) {
        if (!sender.hasPermission("ultikits.menu.admin")) {
            messages.send(sender, messages.key("menu.error.no_permission_command"));
            return;
        }

        menuService.reload();
        int count = menuService.getAllMenus().size();
        messages.send(sender, messages.key("menu.reload.done"), Arg.number("count", count));
    }

    /**
     * Display help message
     */
    @Override
    protected void handleHelp(CommandSender sender) {
        messages.send(sender, messages.key("menu.help.header"));
        sendHelpLine(sender, "/menu <name>", "menu.help.quick_open");
        sendHelpLine(sender, "/menu open <name>", "menu.help.open");
        sendHelpLine(sender, "/menu list", "menu.help.list");
        sendHelpLine(sender, "/menu reload", "menu.help.reload");
    }

    private void sendHelpLine(CommandSender sender, String usage, String key) {
        messages.send(sender, messages.key("menu.help.line"), Arg.string("usage", usage),
                Arg.text("description", Text.of(messages.key(key))));
    }

    /**
     * Core logic for opening a menu. Access is decided by {@link MenuAccess#allowOpen}, the one
     * rule every menu-open path in this module shares, rather than by a check written out here —
     * three copies of the rule are what let the three paths disagree in the first place
     * (UltiKits/UltiMenu#14, UltiKits/UltiMenu#15). Routing this path through it re-checks
     * {@code ultikits.menu.use} that the framework's class-level {@code @CmdExecutor} already
     * enforces for this class, deliberately: that gate protects this class only, and a rule that
     * lives in one caller cannot be the module's rule.
     */
    private void openMenuByName(Player player, String name) {
        MenuDefinition menu = menuService.getMenu(name);

        if (menu == null) {
            messages.send(player, messages.key("menu.error.not_found"), Arg.string("menu", name));
            return;
        }

        if (!MenuAccess.allowOpen(messages, player, menu)) {
            return;
        }

        screens.open(player, menu, menuService);
    }

    /**
     * Tab completion suggestions for menu names
     */
    private List<String> suggestMenuNames(CommandSender sender) {
        return sender instanceof Player ? menuService.getMenuNames() : List.of();
    }
}
