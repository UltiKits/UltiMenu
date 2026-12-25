package com.ultikits.plugins.menu.commands;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.MenuTestFiles;
import com.ultikits.plugins.menu.MenuTestLog;
import com.ultikits.plugins.menu.PluginMain;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

@UltiToolsTest(PluginMain.class)
class MenuCommandsTest {
    @Autowired
    private MenuCommands commands;
    @Autowired
    private PluginMain plugin;
    @Autowired
    private MenuService service;
    @Autowired
    private Messages messages;
    private Path menus;

    @BeforeEach
    void prepare() throws IOException {
        MenuTestLog.language("en", "en");
        menus = MenuTestFiles.emptyMenus(plugin);
        service.reload();
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "LIST", "reload", "open", "help"})
    void quickOpenDoesNotInterceptReservedLabels(String name, ServerMock server) throws IOException {
        createMenu(name.toLowerCase(), "title: Reserved\nsize: 9\n");
        service.reload();
        var player = server.addPlayer();
        player.setOp(true);
        var previous = player.getOpenInventory().getTopInventory();
        commands.onQuickOpen(player, name);
        new TestTime(server).advanceTicks(1);
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(previous);
        assertThat(player.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"menu missing", "menu open missing"})
    void playerGetsTheSameMissingMenuReplyFromBothRoutes(String command, ServerMock server) {
        var player = server.addPlayer();
        player.setOp(true);
        assertThat(server.dispatchCommand(player, command)).isTrue();
        expect(player, "menu.error.not_found", Arg.string("menu", "missing"));
    }

    @ParameterizedTest
    @CsvSource({"false,false,menu.error.no_permission_base", "true,false,menu.error.no_permission_open",
            "true,true,open"})
    void bothRoutesCheckBothPermissions(boolean base, boolean specific, String expected, ServerMock server)
            throws IOException {
        createMenu("shop", "title: Shop\nsize: 9\npermission: menu.test.shop\n");
        service.reload();
        var time = new TestTime(server);
        var framework = server.getPluginManager().getPlugin("UltiTools");
        for (boolean quick : new boolean[]{false, true}) {
            var player = server.addPlayer();
            var attachment = player.addAttachment(framework);
            attachment.setPermission(MenuAccess.BASE_PERMISSION, base);
            attachment.setPermission("menu.test.shop", specific);
            var previous = player.getOpenInventory().getTopInventory();
            if (quick) {
                commands.onQuickOpen(player, "shop");
            } else {
                commands.onOpen(player, "shop");
            }
            time.advanceTicks(1);
            if (expected.equals("open")) {
                assertThat(player.getOpenInventory().getTopInventory()).isNotSameAs(previous);
                assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Shop");
            } else if (base) {
                expect(player, expected);
                assertThat(player.getOpenInventory().getTopInventory()).isSameAs(previous);
            } else {
                expect(player, expected, Arg.string("permission", MenuAccess.BASE_PERMISSION));
                assertThat(player.getOpenInventory().getTopInventory()).isSameAs(previous);
            }
            assertThat(player.nextComponentMessage()).isNull();
        }
    }

    /** UltiKits/UltiMenu#98: a permission of the wrong type is reported, but must keep the menu and button closed. */
    @ParameterizedTest
    @ValueSource(strings = {"[menu.test.shop]", "{menu: test}", "[]", "{}", "2026-12-25", "&self [a, [*self]]"})
    void aPermissionOfAnotherTypeStillRefusesPlayers(String permission, ServerMock server) throws IOException {
        createMenu("closed", "title: Closed\nsize: 9\npermission: " + permission + "\n");
        createMenu("shop", "title: Shop\nsize: 9\nbuttons:\n  button:\n    item: BOOK\n    position: 4\n    open-menu: target\n"
                + "    permission: " + permission + "\n");
        createMenu("target", "title: Target\nsize: 9\n");
        service.reload();
        var time = new TestTime(server);
        var player = server.addPlayer();
        var grants = player.addAttachment(server.getPluginManager().getPlugin("UltiTools"));
        grants.setPermission(MenuAccess.BASE_PERMISSION, true);
        grants.setPermission("menu.test.shop", true);
        var previous = player.getOpenInventory().getTopInventory();

        commands.onOpen(player, "closed");
        time.advanceTicks(1);
        expect(player, "menu.error.no_permission_open");
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(previous);

        commands.onOpen(player, "shop");
        time.advanceTicks(1);
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 4, ClickType.LEFT, InventoryAction.PICKUP_ALL));
        time.advanceTicks(3);
        expect(player, "menu.error.no_permission_button");
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Shop");
    }

    @Test
    void emptyMenuPermissionDoesNotPreventOpen(ServerMock server) throws IOException {
        createMenu("shop", "title: Shop\nsize: 9\npermission: ''\n");
        service.reload();
        var player = server.addPlayer();
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), MenuAccess.BASE_PERMISSION, true);
        assertThat(server.dispatchCommand(player, "menu open shop")).isTrue();
        new TestTime(server).advanceTicks(1);
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Shop");
    }

    @Test
    void nullDefinitionIsAProgrammingErrorNotAPlayerRefusal(ServerMock server) {
        var player = server.addPlayer();
        assertThatNullPointerException().isThrownBy(() -> MenuAccess.allowOpen(messages, player, null))
                .withMessage("menu must not be null");
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void listAndReloadObserveActualDiskStateAndPermission(ServerMock server) throws IOException {
        var player = server.addPlayer();
        player.setOp(true);
        var attachment = player.addAttachment(server.getPluginManager().getPlugin("UltiTools"));
        attachment.setPermission("ultikits.menu.admin", false);
        assertThat(server.dispatchCommand(player, "menu list")).isTrue();
        expect(player, "menu.list.empty");
        createMenu("market", "title: Market\nsize: 9\n");
        createMenu("rules", "title: Rules\nsize: 9\n");
        assertThat(server.dispatchCommand(player, "menu reload")).isTrue();
        expect(player, "menu.error.no_permission_command");
        assertThat(service.getMenuNames()).isEmpty();

        attachment.setPermission("ultikits.menu.admin", true);
        assertThat(server.dispatchCommand(player, "menu reload")).isTrue();
        expect(player, "menu.reload.done", Arg.number("count", 2));
        assertThat(server.dispatchCommand(player, "menu list")).isTrue();
        expect(player, "menu.list.header");
        for (var name : service.getMenuNames()) {
            expect(player, "menu.list.entry", Arg.string("menu", name),
                    Arg.text("title", Text.literal(Component.text(name.equals("market") ? "Market" : "Rules"))));
        }
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void suggestionProviderReturnsAllLoadedMenuNames(ServerMock server) throws Exception {
        for (var name : new String[]{"spawn", "shop", "rules"}) {
            createMenu(name, "size: 9\n");
        }
        service.reload();
        var method = MenuCommands.class.getDeclaredMethod("suggestMenuNames", CommandSender.class);
        method.setAccessible(true);
        assertThat(method.invoke(commands, server.addPlayer())).isInstanceOfSatisfying(java.util.List.class,
                names -> assertThat(names).containsExactlyInAnyOrder("spawn", "shop", "rules"));
        assertThat(method.invoke(commands, server.getConsoleSender())).isEqualTo(java.util.List.of());
    }

    private void createMenu(String name, String yaml) throws IOException {
        Files.writeString(menus.resolve(name + ".yml"), yaml);
    }

    private void expect(PlayerMock player, String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(player, messages.key(key), args);
    }
}
