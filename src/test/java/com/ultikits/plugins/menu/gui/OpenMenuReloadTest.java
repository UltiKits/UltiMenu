package com.ultikits.plugins.menu.gui;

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
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.ServicePriority;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** What an open menu does after the menu files are loaded again. Uses the real menu service and files. */
@UltiToolsTest(PluginMain.class)
class OpenMenuReloadTest {
    private static final AtomicInteger IDS = new AtomicInteger();
    @Autowired
    private PluginMain plugin;
    @Autowired
    private MenuService service;
    @Autowired
    private Messages messages;
    private final AtomicInteger balance = new AtomicInteger(100);
    private final List<String> executed = new ArrayList<>();
    private ServerMock server;
    private TestTime time;
    private Path menus;
    private Economy economy;
    private String label;
    private PlayerMock player;
    private PermissionAttachment permissions;

    @BeforeEach
    void prepare(ServerMock server) throws IOException {
        MenuTestLog.language("en", "en");
        this.server = server;
        time = new TestTime(server);
        menus = MenuTestFiles.emptyMenus(plugin);
        label = "openmenureload" + IDS.incrementAndGet();
        server.getCommandMap().register("menutest", new Command(label) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] arguments) {
                executed.add(arguments[0]);
                if (arguments[0].equals("reload")) {
                    service.reload();
                }
                return true;
            }
        });
        registerEconomy();
        player = server.addPlayer();
        permissions = player.addAttachment(server.getPluginManager().getPlugin("UltiTools"));
        permissions.setPermission(MenuAccess.BASE_PERMISSION, true);
    }

    @AfterEach
    void unregisterEconomy() {
        server.getServicesManager().unregister(Economy.class, economy);
    }

    @Test
    void aChangedButtonIsUsedOnlyAfterTheMenuIsOpenedAgain() throws IOException {
        shop("", "price: 10", "old");
        service.reload();
        open("shop");
        shop("", "price: 25", "new");
        service.reload();

        click();
        assertRefusedAndClosed();

        open("shop");
        click();
        expect("menu.economy.charged", Arg.string("price", "25.0"));
        assertThat(executed).containsExactly("new");
        assertThat(balance).hasValue(75);
        assertThat(title()).isEqualTo("Shop");
    }

    @Test
    void anUnchangedMenuMustBeOpenedAgainToo() throws IOException {
        shop("", "price: 10", "same");
        service.reload();
        open("shop");
        service.reload();
        click();
        assertRefusedAndClosed();
    }

    @Test
    void aDeletedMenuNoLongerRunsItsButtons() throws IOException {
        shop("", "price: 10", "old");
        service.reload();
        open("shop");
        Files.delete(menus.resolve("shop.yml"));
        service.reload();
        click();
        assertRefusedAndClosed();
    }

    @Test
    void aMenuThatNowNeedsAPermissionIsClosedAndCannotBeOpenedAgain() throws IOException {
        shop("", "price: 10", "old");
        service.reload();
        open("shop");
        shop("permission: fixture.shop", "price: 10", "old");
        service.reload();
        click();
        assertRefusedAndClosed();

        open("shop");
        expect("menu.error.no_permission_open");
        assertThat(title()).isNotEqualTo("Shop");
    }

    /** The reload message comes before the button's own checks, whose rules may have changed as well. */
    @Test
    void theOldButtonPermissionIsNotReported() throws IOException {
        shop("", "permission: fixture.button", "old");
        service.reload();
        open("shop");
        shop("", "", "new");
        service.reload();
        click();
        assertRefusedAndClosed();
    }

    @Test
    void aSubMenuButtonDoesNotNavigateAfterAReload() throws IOException {
        child("Old child");
        shop("", "open-menu: child", "old");
        service.reload();
        open("shop");
        child("New child");
        service.reload();
        click();
        assertRefusedAndClosed();
    }

    /** The click was accepted before the reload, so it stays paid for; only the replaced sub-menu does not open. */
    @ParameterizedTest
    @ValueSource(strings = {"changed", "deleted"})
    void aCommandThatReloadsTheMenusKeepsTheOldSubMenuClosed(String change) throws IOException {
        child("Old child");
        shop("", "price: 10\n    open-menu: child", "reload");
        service.reload();
        open("shop");
        if (change.equals("deleted")) {
            Files.delete(menus.resolve("child.yml"));
        } else {
            child("New child");
        }
        click();
        expect("menu.economy.charged", Arg.string("price", "10.0"));
        expect("menu.error.reloaded");
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(executed).containsExactly("reload");
        assertThat(balance).hasValue(90);
        assertThat(title()).isNotIn("Shop", "Old child", "New child");
    }

    @Test
    void withoutAReloadAMenuStaysOpenAndItsSubMenuOpens() throws IOException {
        child("Child");
        shop("", "price: 10", "stay");
        service.reload();
        open("shop");
        click();
        expect("menu.economy.charged", Arg.string("price", "10.0"));
        assertThat(executed).containsExactly("stay");
        assertThat(balance).hasValue(90);
        assertThat(title()).isEqualTo("Shop");

        shop("", "open-menu: child", "navigate");
        service.reload();
        open("shop");
        click();
        assertThat(executed).containsExactly("stay", "navigate");
        assertThat(title()).isEqualTo("Child");
        assertThat(player.nextComponentMessage()).isNull();
    }

    /** The click is charged on the tick after it arrives; its commands run one tick later. */
    @Test
    void commandsPaidForBeforeAReloadStillRunOnce() throws IOException {
        shop("", "price: 10", "old");
        service.reload();
        open("shop");
        fire();
        for (int tick = 0; tick < 5 && balance.get() == 100; tick++) {
            time.advanceTicks(1);
        }
        assertThat(balance).hasValue(90);
        assertThat(executed).isEmpty();
        shop("", "price: 25", "new");
        service.reload();
        time.advanceTicks(3);
        assertThat(executed).containsExactly("old");
        assertThat(balance).hasValue(90);
        expect("menu.economy.charged", Arg.string("price", "10.0"));
        assertThat(player.nextComponentMessage()).isNull();
    }

    private void assertRefusedAndClosed() {
        expect("menu.error.reloaded");
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(executed).isEmpty();
        assertThat(balance).hasValue(100);
        assertThat(title()).isNotIn("Shop", "Old child", "New child");
    }

    private void shop(String menuLine, String buttonLine, String command) throws IOException {
        Files.writeString(menus.resolve("shop.yml"), """
                title: Shop
                size: 9
                %s
                buttons:
                  button:
                    item: BOOK
                    position: 4
                    close-on-click: false
                    player-commands: ['%s %s']
                    %s
                """.formatted(menuLine, label, command, buttonLine));
    }

    private void child(String title) throws IOException {
        Files.writeString(menus.resolve("child.yml"), "title: " + title + "\nsize: 9\n");
    }

    private void open(String menu) {
        assertThat(server.dispatchCommand(player, "menu open " + menu)).isTrue();
        time.advanceTicks(1);
    }

    /** Right clicks: the grid suppresses a second left click on the same slot that follows too soon. */
    private void click() {
        fire();
        time.advanceTicks(4);
    }

    private void fire() {
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 4, ClickType.RIGHT, InventoryAction.PICKUP_HALF));
    }

    private String title() {
        return LegacyConfigText.plain(player.getOpenInventory().title());
    }

    private void expect(String key, Arg... arguments) {
        new MessageAssertions(messages).assertMessage(player, messages.key(key), arguments);
    }

    private void registerEconomy() {
        var vault = server.getPluginManager().getPlugin("Vault");
        if (vault == null) {
            vault = MockBukkit.createMockPlugin("Vault");
        }
        economy = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(), new Class<?>[]{Economy.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "has" -> balance.get() >= (double) arguments[1];
                    case "withdrawPlayer" -> new EconomyResponse((double) arguments[1],
                            balance.addAndGet(-(int) (double) arguments[1]), EconomyResponse.ResponseType.SUCCESS, null);
                    case "format" -> arguments[0].toString();
                    case "getName" -> "Menu reload test economy";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        server.getServicesManager().register(Economy.class, economy, vault, ServicePriority.Normal);
    }
}
