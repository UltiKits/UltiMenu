package com.ultikits.plugins.menu.services;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.commands.MenuCommands;
import com.ultikits.plugins.menu.gui.MenuScreens;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Owns per-file Bukkit command instances. All calls follow the synchronous module lifecycle. */
final class MenuCommandRegistry {
    private final UltiToolsPlugin plugin;
    private final Messages messages;
    private final MenuCommands opener;
    private final List<MenuCommand> registered = new ArrayList<>();
    private CommandMap commandMap;

    MenuCommandRegistry(UltiToolsPlugin plugin, Messages messages, MenuService service, MenuScreens screens) {
        this.plugin = plugin;
        this.messages = messages;
        this.opener = new MenuCommands(messages, service, screens);
    }

    void replace(Map<String, MenuDefinition> definitions) {
        boolean changed = clear();
        Map<String, List<String>> filesByCommand = new TreeMap<>();
        for (Map.Entry<String, MenuDefinition> entry : definitions.entrySet()) {
            String label = entry.getValue().getOpenCommand();
            if (label != null) {
                filesByCommand.computeIfAbsent(label, ignored -> new ArrayList<>()).add(entry.getKey());
            }
        }
        for (Map.Entry<String, List<String>> entry : filesByCommand.entrySet()) {
            String label = entry.getKey();
            String files = String.join(", ", entry.getValue());
            if (entry.getValue().size() > 1) {
                warn(label, files, files);
                continue;
            }
            if ("menu".equals(label)) {
                warn(label, files, "UltiMenu /menu");
                continue;
            }
            if (commandMap == null) commandMap = Bukkit.getCommandMap();
            Command existing = commandMap.getCommand(label);
            if (existing == null) existing = commandMap.getCommand("ultimenu:" + label);
            if (existing != null) {
                warn(label, files, owner(existing));
                continue;
            }
            MenuCommand command = new MenuCommand(label, definitions.get(entry.getValue().get(0)).getFileName());
            commandMap.register("ultimenu", command);
            registered.add(command);
            changed = true;
        }
        if (changed) refreshPlayers();
    }

    private String owner(Command command) {
        if (command instanceof PluginCommand) {
            PluginCommand pluginCommand = (PluginCommand) command;
            return pluginCommand.getPlugin().getName() + " /" + command.getName()
                    + " (" + pluginCommand.getExecutor().getClass().getName() + ")";
        }
        return command.getClass().getName() + " /" + command.getName();
    }

    private void warn(String label, String file, String owner) {
        plugin.getLogger().warn(serverText("menu.log.command_collision", Arg.string("label", label),
                Arg.string("file", file), Arg.string("owner", owner)));
    }

    private String serverText(String key, Arg... args) {
        return LegacyConfigText.plain(messages.render(messages.key(key), Audience.empty(), args));
    }

    void close() {
        if (clear()) refreshPlayers();
    }

    private boolean clear() {
        if (registered.isEmpty()) return false;
        for (MenuCommand command : registered) {
            command.active = false;
            var commands = commandMap.getKnownCommands();
            List<String> labels = commands.entrySet().stream().filter(entry -> entry.getValue() == command)
                    .map(Map.Entry::getKey).toList();
            labels.forEach(commands::remove);
            command.unregister(commandMap);
        }
        registered.clear();
        return true;
    }

    private void refreshPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) player.updateCommands();
    }

    private final class MenuCommand extends Command {
        private final String menuName;
        private boolean active = true;

        MenuCommand(String label, String menuName) {
            super(label, serverText("menu.command.description"), "/" + label, Collections.emptyList());
            this.menuName = menuName;
            setPermission(MenuAccess.BASE_PERMISSION);
        }

        @Override
        public boolean execute(CommandSender sender, String label, String[] arguments) {
            if (!active) return true;
            if (!(sender instanceof Player)) {
                messages.send(sender, messages.key("menu.error.player_only"));
            } else if (arguments.length != 0) {
                messages.send(sender, messages.key("menu.command.usage"), Arg.string("label", label));
            } else {
                opener.onOpen((Player) sender, menuName);
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String alias, String[] arguments) {
            return Collections.emptyList();
        }
    }
}
