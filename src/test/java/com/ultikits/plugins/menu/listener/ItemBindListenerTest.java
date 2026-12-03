package com.ultikits.plugins.menu.listener;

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
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(PluginMain.class)
class ItemBindListenerTest {
    @Autowired
    private PluginMain plugin;
    @Autowired
    private ItemBindListener listener;
    @Autowired
    private MenuService service;
    @Autowired
    private Messages messages;
    private Path menus;

    @BeforeEach
    void prepare() throws IOException {
        MenuTestLog.language("en", "en");
        menus = MenuTestFiles.emptyMenus(plugin);
    }

    @ParameterizedTest
    @EnumSource(Action.class)
    void onlyRightClickWithMatchingItemCanOpen(Action action, ServerMock server) throws IOException {
        setup("bound", "bind-item: COMPASS\n");
        var player = server.addPlayer();
        player.setOp(true);
        player.getInventory().setItemInMainHand(item(Material.COMPASS, null));
        boolean rightClick = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        checkClick(server, player, action, EquipmentSlot.HAND, rightClick, rightClick ? "bound" : null);
        assertThat(player.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", textBlock = """
            COMPASS,COMPASS,null,null,null,null,true
            COMPASS,STICK,null,null,null,null,false
            null,COMPASS,null,null,null,null,false
            COMPASS,COMPASS,&6Server Menu,§bServer Menu,null,null,true
            COMPASS,COMPASS,Server Menu,Alternative,null,null,false
            COMPASS,COMPASS,Server Menu,null,null,null,false
            COMPASS,COMPASS,null,null,&aRight-click,Press Right-click here,true
            COMPASS,COMPASS,null,null,Right-click,Other,false
            COMPASS,COMPASS,null,null,Right-click,null,false
            COMPASS,COMPASS,&AServer Menu,&AServer Menu,&DUse,§dUse now,true
            """)
    void checksMaterialColorInsensitiveNameAndLoreSubstring(String bindMaterial, Material actualMaterial,
                                                            String bindName, String actualName, String bindLore,
                                                            String actualLore, boolean matches, ServerMock server)
            throws IOException {
        var definition = new StringBuilder();
        if (bindMaterial != null) definition.append("bind-item: ").append(bindMaterial).append('\n');
        if (bindName != null) definition.append("bind-name: '").append(bindName).append("'\n");
        if (bindLore != null) definition.append("bind-lore: '").append(bindLore).append("'\n");
        setup("bound", definition.toString());
        var player = server.addPlayer();
        player.setOp(true);
        player.getInventory().setItemInMainHand(actualLore == null ? item(actualMaterial, actualName)
                : item(actualMaterial, actualName, "Other line", actualLore));
        checkClick(server, player, Action.RIGHT_CLICK_AIR, EquipmentSlot.HAND, matches, matches ? "bound" : null);
        assertThat(player.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"HAND,false,false,false", "OFF_HAND,false,true,false", "HAND,true,false,false",
            "HAND,true,false,true", "HAND,true,true,false"})
    void itemAndHandDoNotBypassBaseOrMenuPermission(EquipmentSlot hand, boolean base, boolean specific,
                                                   boolean noExtraPermission, ServerMock server) throws IOException {
        setup("bound", "bind-item: COMPASS\n" + (noExtraPermission ? "" : "permission: fixture.menu\n"));
        var player = server.addPlayer();
        var attachment = player.addAttachment(server.getPluginManager().getPlugin("UltiTools"));
        attachment.setPermission(MenuAccess.BASE_PERMISSION, base);
        attachment.setPermission("fixture.menu", specific);
        player.getInventory().setItem(hand, item(Material.COMPASS, null));
        boolean opened = base && (specific || noExtraPermission);
        checkClick(server, player, Action.RIGHT_CLICK_AIR, hand, true, opened ? "bound" : null);
        var assertions = new MessageAssertions(messages);
        if (!base) {
            assertions.assertMessage(player, messages.key("menu.error.no_permission_base"),
                    Arg.string("permission", MenuAccess.BASE_PERMISSION));
        } else if (!opened) {
            assertions.assertMessage(player, messages.key("menu.error.no_permission_open"));
        }
        assertThat(player.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"DIAMOND,true,main", "DIRT,true,off", "DIAMOND,false,none"})
    void mainHandWinsAndOnlyAMismatchFallsThrough(Material mainMaterial, boolean mainAllowed, String expected,
                                                  ServerMock server) throws IOException {
        setup("main", "bind-item: DIAMOND\npermission: fixture.main\n");
        setup("off", "bind-item: COMPASS\n");
        var player = server.addPlayer();
        var attachment = player.addAttachment(server.getPluginManager().getPlugin("UltiTools"));
        attachment.setPermission(MenuAccess.BASE_PERMISSION, true);
        attachment.setPermission("fixture.main", mainAllowed);
        player.getInventory().setItemInMainHand(item(mainMaterial, null));
        player.getInventory().setItemInOffHand(item(Material.COMPASS, null));
        checkClick(server, player, Action.RIGHT_CLICK_AIR, EquipmentSlot.HAND, true,
                expected.equals("none") ? null : expected);
        if (!mainAllowed) {
            new MessageAssertions(messages).assertMessage(player, messages.key("menu.error.no_permission_open"));
        }
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void legacyNameNormalizationHandlesNullAndBothColorCodeForms() throws Exception {
        var normalize = ItemBindListener.class.getDeclaredMethod("normalizeText", String.class);
        normalize.setAccessible(true);
        assertThat(normalize.invoke(listener, (String) null)).isEqualTo("");
        assertThat(normalize.invoke(listener, "&BServer §6Menu")).isEqualTo("Server Menu");
        assertThat(normalize.invoke(listener, "plain text")).isEqualTo("plain text");
    }

    private void setup(String title, String contents) throws IOException {
        Files.writeString(menus.resolve(title + ".yml"), "title: '" + title + "'\nsize: 9\n" + contents);
        service.reload();
    }

    private static ItemStack item(Material material, String name, String... lore) {
        var stack = new ItemStack(material);
        stack.editMeta(meta -> {
            if (name != null) {
                meta.customName(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                        .legacySection().deserialize(name));
            }
            if (lore.length > 0) {
                meta.lore(Arrays.stream(lore).map(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                        .legacySection()::deserialize).toList());
            }
        });
        return stack;
    }

    private static void checkClick(ServerMock server, PlayerMock player, Action action, EquipmentSlot hand,
                                   boolean cancelled, String expectedTitle) {
        var previous = player.getOpenInventory().getTopInventory();
        var held = player.getInventory().getItem(hand);
        var event = new PlayerInteractEvent(player, action, held, player.getLocation().getBlock(), BlockFace.UP, hand);
        event.setCancelled(false);
        server.getPluginManager().callEvent(event);
        new TestTime(server).advanceTicks(1);
        assertThat(event.isCancelled()).isEqualTo(cancelled);
        if (expectedTitle == null) {
            assertThat(player.getOpenInventory().getTopInventory()).isSameAs(previous);
        } else {
            assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo(expectedTitle);
        }
    }
}
