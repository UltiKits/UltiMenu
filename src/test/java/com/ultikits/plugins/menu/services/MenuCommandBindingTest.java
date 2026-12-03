package com.ultikits.plugins.menu.services;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.MenuTestFiles;
import com.ultikits.plugins.menu.MenuTestLog;
import com.ultikits.plugins.menu.PluginMain;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.PreDestroy;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(PluginMain.class)
class MenuCommandBindingTest {
    @Autowired
    private PluginMain plugin;
    @Autowired
    private MenuService service;
    @Autowired
    private Messages messages;
    private Path directory;
    private MenuTestLog log;
    private CommandMap map;
    private PlayerMock player;
    private Plugin framework;
    private TestTime time;

    @BeforeEach
    void setUp(ServerMock server) throws Exception {
        MenuTestLog.language("en", "en");
        directory = MenuTestFiles.emptyMenus(plugin).getParent();
        map = server.getCommandMap();
        player = server.addPlayer();
        framework = server.getPluginManager().getPlugin("UltiTools");
        time = new TestTime(server);
        service.reload();
        log = new MenuTestLog();
    }

    @AfterEach
    void tearDown() {
        ((MenuServiceImpl) service).unregisterMenuCommands();
        for (var label : new String[]{"shop", "ultimenu:shop", "store", "ultimenu:store"}) {
            map.getKnownCommands().remove(label);
        }
        log.close();
    }

    private void write(String file, String yaml) throws Exception {
        Files.write(directory.resolve("menus").resolve(file), yaml.getBytes(StandardCharsets.UTF_8));
    }

    private MenuServiceImpl load(String yaml) throws Exception {
        write("shop.yml", yaml);
        service.reload();
        return (MenuServiceImpl) service;
    }

    private void destroy(MenuServiceImpl service) throws Exception {
        boolean found = false;
        for (Method method : service.getClass().getDeclaredMethods()) {
            if (method.isAnnotationPresent(PreDestroy.class)) {
                method.setAccessible(true);
                method.invoke(service);
                found = true;
            }
        }
        assertThat(found).as("framework lifecycle cleanup hook").isTrue();
    }

    @Test
    void registersOnlyNewOptInAndNeverWritesOperatorFile() throws Exception {
        String yaml = "open-command: Shop\ncommand: legacy\n";
        load(yaml);
        assertThat(map.getCommand("shop")).isNotNull();
        assertThat(map.getCommand("ultimenu:shop")).isSameAs(map.getCommand("shop"));
        assertThat(map.getCommand("legacy")).isNull();
        assertThat(new String(Files.readAllBytes(directory.resolve("menus/shop.yml")), StandardCharsets.UTF_8))
                .isEqualTo(yaml);
        assertThat(log.messages(Level.WARNING)).singleElement().asString().contains("'command'");
    }

    @Test
    void reloadReplacesCommandAndUnregistersDeletedOrInvalidMenus() throws Exception {
        MenuServiceImpl service = load("open-command: shop\n");
        Command old = map.getCommand("shop");
        assertThat(old).isNotNull();
        write("shop.yml", "open-command: store\n");
        service.reload();
        assertThat(map.getCommand("shop")).isNull();
        assertThat(map.getCommand("ultimenu:shop")).isNull();
        assertThat(map.getCommand("store")).isNotNull();
        old.execute(player, "shop", new String[0]);
        assertThat(player.nextComponentMessage()).isNull();
        write("shop.yml", "size: 10\nopen-command: store\n");
        service.reload();
        assertThat(map.getCommand("store")).isNull();
        write("shop.yml", "open-command: store\n");
        service.reload();
        Files.delete(directory.resolve("menus/shop.yml"));
        service.reload();
        assertThat(map.getCommand("store")).isNull();
        assertThat(map.getCommand("ultimenu:store")).isNull();
    }

    @Test
    void reloadRemovalAndFileRenameFollowCurrentDefinition() throws Exception {
        MenuServiceImpl service = load("open-command: shop\ntitle: Renamed shop\n");
        assertThat(map.getCommand("shop")).isNotNull();
        Files.move(directory.resolve("menus/shop.yml"), directory.resolve("menus/renamed.yml"));
        service.reload();
        player.addAttachment(framework, MenuAccess.BASE_PERMISSION, true);
        map.getCommand("shop").execute(player, "shop", new String[0]);
        time.advanceTicks(1);
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Renamed shop");
        write("renamed.yml", "title: no binding\n");
        service.reload();
        assertThat(map.getCommand("shop")).isNull();
    }

    @Test
    void refusesEveryDuplicateAndNamesBothFiles() throws Exception {
        write("other.yml", "open-command: SHOP\n");
        MenuServiceImpl service = load("open-command: shop\n");
        assertThat(map.getCommand("shop")).isNull();
        assertThat(service.getAllMenus()).hasSize(2);
        assertThat(log.messages(Level.WARNING)).singleElement().asString().contains("shop.yml", "other.yml");
    }

    @Test
    void refusesReservedMenuBeforeFrameworkRegistersIt() throws Exception {
        var existing = map.getCommand("menu");
        load("open-command: menu\n");
        assertThat(map.getCommand("menu")).isSameAs(existing);
        assertThat(log.messages(Level.WARNING)).singleElement().asString().contains("shop.yml", "UltiMenu /menu");
    }

    @ParameterizedTest
    @ValueSource(strings = {"shop", "ultimenu:shop"})
    void neverReplacesAnotherOwnersBareOrFallbackLabel(String label) throws Exception {
        Command external = foreignCommand();
        map.getKnownCommands().put(label, external);
        load("open-command: shop\n");
        assertThat(map.getCommand(label)).isSameAs(external);
        assertThat(map.getKnownCommands().values()).doesNotContainNull();
        assertThat(log.messages(Level.WARNING)).singleElement().asString().contains("shop.yml", "foreign");
        if (!label.equals("shop")) assertThat(map.getCommand("shop")).isNull();
    }

    @Test
    void pluginCollisionNamesPluginAndExecutorAndCanRecoverOnReload() throws Exception {
        var constructor = PluginCommand.class.getDeclaredConstructor(String.class, Plugin.class);
        constructor.setAccessible(true);
        var external = constructor.newInstance("shop", MockBukkit.createMockPlugin("ForeignPlugin"));
        CommandExecutor executor = (sender, command, label, arguments) -> true;
        external.setExecutor(executor);
        map.getKnownCommands().put("shop", external);
        MenuServiceImpl service = load("open-command: shop\n");
        assertThat(log.messages(Level.WARNING)).singleElement().asString()
                .contains("ForeignPlugin", executor.getClass().getName(), "shop.yml");
        assertThat(map.getCommand("shop")).isSameAs(external);
        map.getKnownCommands().remove("shop");
        service.reload();
        assertThat(map.getCommand("shop")).isNotNull().isNotSameAs(external);
    }

    @Test
    void cleanupPurgesExactInstancesButPreservesAReplacement() throws Exception {
        MenuServiceImpl service = load("open-command: shop\n");
        Command original = map.getCommand("shop");
        assertThat(original).isNotNull();
        Command replacement = foreignCommand();
        map.getKnownCommands().put("shop", replacement);
        destroy(service);
        assertThat(map.getCommand("shop")).isSameAs(replacement);
        assertThat(map.getCommand("ultimenu:shop")).isNull();
        original.execute(player, "shop", new String[0]);
        assertThat(player.nextComponentMessage()).isNull();
        destroy(service);
    }

    @Test
    void consoleAndArgumentsAreRefusedAndTabSuggestionsAreEmpty() throws Exception {
        load("open-command: shop\n");
        Command command = map.getCommand("shop");
        assertThat(command).isNotNull();
        var console = new ConsoleCommandSenderMock();
        command.execute(console, "shop", new String[0]);
        assertThat(LegacyConfigText.plain(console.nextComponentMessage())).isEqualTo("Only players can open menus!");
        command.execute(player, "ultimenu:shop", new String[]{"extra"});
        expect("menu.command.usage", Arg.string("label", "ultimenu:shop"));
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(command.tabComplete(player, "shop", new String[]{""})).isEmpty();
    }

    @Test
    void sharesBaseAndMenuPermissionsAndOpensOnlyWhenBothHold() throws Exception {
        load("open-command: shop\npermission: shop.vip\ntitle: Shop test\n");
        Command command = map.getCommand("shop");
        assertThat(command).isNotNull();
        var previous = player.getOpenInventory().getTopInventory();
        var permission = player.addAttachment(framework);
        permission.setPermission(MenuAccess.BASE_PERMISSION, false);
        command.execute(player, "shop", new String[0]);
        expect("menu.error.no_permission_base", Arg.string("permission", MenuAccess.BASE_PERMISSION));
        time.advanceTicks(1);
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(previous);
        permission.setPermission(MenuAccess.BASE_PERMISSION, true);
        command.execute(player, "shop", new String[0]);
        expect("menu.error.no_permission_open");
        time.advanceTicks(1);
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(previous);
        permission.setPermission("shop.vip", true);
        command.execute(player, "shop", new String[0]);
        time.advanceTicks(1);
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Shop test");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/shop", "foreign:shop", "shop args", "123", "[]", "true", "12345678901234567890123456789012345"})
    void invalidBindingsWarnWithoutDiscardingMenu(String value) throws Exception {
        MenuServiceImpl service = load("open-command: " + value + "\n");
        assertThat(service.getMenu("shop")).isNotNull();
        assertThat(map.getCommand("shop")).isNull();
        assertThat(log.messages(Level.WARNING)).singleElement().asString().contains("open-command", "shop.yml");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "''"})
    void emptyBindingIsDisabledWithoutWarning(String value) throws Exception {
        load("open-command: " + value + "\n");
        assertThat(map.getCommand("shop")).isNull();
        assertThat(log.messages(Level.WARNING)).isEmpty();
    }

    private void expect(String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(player, messages.key(key), args);
    }

    private static Command foreignCommand() {
        return new Command("foreign") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] arguments) {
                return true;
            }
        };
    }
}
