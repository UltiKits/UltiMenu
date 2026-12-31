package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.MenuTestFiles;
import com.ultikits.plugins.menu.MenuTestLog;
import com.ultikits.plugins.menu.PluginMain;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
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
import org.junit.jupiter.params.provider.CsvSource;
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

    private boolean withdrawFailure, refundFailure;
    private int withdrawals;
    private int deposits;
    private Runnable duringCommand = () -> {};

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
                duringCommand.run();
                if (arguments[0].equals("throw")) throw new IllegalStateException();
                if (arguments[0].equals("false")) return false;
                if (arguments[0].equals("replace")) server.dispatchCommand(player, "menu child");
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

    @ParameterizedTest
    @ValueSource(strings = {"paid", "false", "throw", "reload", "denied", "missing", "poor", "withdraw", "offline", "replace",
            "unavailable", "button", "target", "removed", "escape", "chest"})
    void modernClick(String scenario, TestDialogs dialogs) throws IOException {
        String extra = switch (scenario) {
            case "button" -> "permission: example.trade";
            case "target", "chest" -> "open-menu: child";
            case "removed" -> "open-menu: absent";
            default -> "";
        };
        shop("style: modern", "price: 10\n    " + extra, scenario);
        permissions.setPermission("example.trade", true);
        Files.writeString(menus.resolve("child.yml"), "title: Child\npermission: example.trade\n");
        if (scenario.equals("missing")) {
            Path path = menus.resolve("shop.yml");
            Files.writeString(path, Files.readString(path).replace(label, "unknowncommand"));
        }
        service.reload();
        open("shop");
        time.advanceTicks(3);
        assertThat(dialogs.layout(player)).isPresent();
        switch (scenario) {
            case "reload" -> service.reload();
            case "poor" -> balance.set(1);
            case "denied" -> permissions.setPermission(MenuAccess.BASE_PERMISSION, false);
            case "withdraw" -> withdrawFailure = true;
            case "button", "target" -> permissions.setPermission("example.trade", false);
            case "unavailable" -> unregisterEconomy();
        }
        if (scenario.equals("escape")) dialogs.close(player);
        else dialogs.clickName(player, "Book");
        if (scenario.equals("paid")) dialogs.clickName(player, "Book");
        if (scenario.equals("offline")) {
            for (int i = 0; i < 4 && withdrawals == 0; i++) time.advanceTicks(1);
            assertThat(executed).isEmpty();
            player.disconnect();
        }
        time.advanceTicks(10);
        boolean dispatched = List.of("paid", "false", "throw", "replace", "chest").contains(scenario);
        assertThat(executed).isEqualTo(dispatched ? List.of(scenario) : List.of());
        assertThat(withdrawals).isEqualTo(dispatched || scenario.equals("withdraw") || scenario.equals("offline") ? 1 : 0);
        assertThat(deposits).isEqualTo(scenario.equals("throw") || scenario.equals("offline") ? 1 : 0);
        assertThat(balance).hasValue(scenario.equals("poor") ? 1 : dispatched && deposits == 0 ? 90 : 100);
        if (scenario.equals("replace") || scenario.equals("chest")) assertThat(title()).isEqualTo("Child");
        if (scenario.equals("reload") || scenario.equals("escape")) assertThat(dialogs.current(player)).isEmpty();
        if (List.of("removed", "target", "button", "poor", "withdraw", "missing", "unavailable").contains(scenario))
            assertThat(String.join("", dialogs.layout(player).orElseThrow().lines()))
                    .containsAnyOf("No charge made.", "You were not charged.");
    }

    @ParameterizedTest
    @CsvSource({
            "en,withdraw,Withdrawal failed! No charge made.",
            "zh,withdraw,扣款失败！ 未扣款",
            "en,false,'Command returned failure. Charged, no refund.'",
            "zh,false,指令返回失败，已扣款未退款",
            "en,refund,A menu command failed. Refund unconfirmed. Please contact an administrator.",
            "zh,refund,菜单命令执行失败，无法确认退款，请联系管理员。",
            "en,throw,A menu command failed. Your payment was refunded.",
            "zh,throw,菜单命令执行失败，已退还费用。",
            "en,paid,Charged 10. Sent command for Book.",
            "zh,paid,已扣 10，Book指令已发出"
    })
    void wholeOutcomeIsVisible(String lang, String scenario, String expected, TestDialogs dialogs) throws IOException {
        MenuTestLog.language(lang, lang);
        withdrawFailure = scenario.equals("withdraw");
        refundFailure = scenario.equals("refund");
        shop("style: modern", "price: 10", refundFailure ? "throw" : scenario);
        service.reload();
        open("shop");
        time.advanceTicks(4);
        dialogs.clickName(player, "Book");
        time.advanceTicks(10);
        assertThat(String.join("", dialogs.layout(player).orElseThrow().lines()).replace(" ", ""))
                .contains(expected.replace(" ", ""));
        assertThat(withdrawals).isEqualTo(1);
        assertThat(deposits).isEqualTo(refundFailure || scenario.equals("throw") ? 1 : 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"paid", "escape", "disconnect", "death", "throw", "refundFailure", "withdraw", "stayOpen"})
    void paidCommandHandoff(String scenario, TestDialogs dialogs) throws IOException {
        var visible = new ArrayList<Boolean>();
        Files.writeString(menus.resolve("child.yml"), "style: modern\ntitle: Child\ntext: Welcome\n");
        duringCommand = () -> {
            visible.add(dialogs.current(player).isPresent());
            if (scenario.equals("paid")) server.dispatchCommand(player, "menu child");
        };
        withdrawFailure = scenario.equals("withdraw");
        refundFailure = scenario.equals("refundFailure");
        shop("style: modern", "price: 10", scenario);
        if (!scenario.equals("stayOpen")) {
            Path path = menus.resolve("shop.yml");
            Files.writeString(path, Files.readString(path).replace("close-on-click: false", ""));
        }
        service.reload();
        open("shop");
        time.advanceTicks(4);
        dialogs.clickName(player, "Book");
        for (int i = 0; i < 4 && withdrawals == 0; i++) time.advanceTicks(1);
        assertThat(withdrawals).isOne();
        assertThat(executed).isEmpty();
        switch (scenario) {
            case "escape", "refundFailure", "stayOpen" -> dialogs.close(player);
            case "death" -> player.setHealth(0);
            case "disconnect" -> player.disconnect();
        }
        time.advanceTicks(12);
        boolean ran = scenario.equals("paid") || scenario.equals("throw");
        assertThat(executed).isEqualTo(ran ? List.of(scenario) : List.of());
        assertThat(visible).isEqualTo(ran ? List.of(false) : List.of());
        assertThat(withdrawals).isOne();
        assertThat(deposits).isEqualTo(scenario.equals("paid") || withdrawFailure ? 0 : 1);
        assertThat(balance).hasValue(scenario.equals("paid") || refundFailure ? 90 : 100);
        if (scenario.equals("paid")) assertThat(dialogs.layout(player).orElseThrow().lines()).contains("Welcome");
        if (scenario.equals("throw")) assertThat(dialogs.current(player)).isEmpty();
        if (List.of("escape", "death", "stayOpen", "refundFailure").contains(scenario)) {
            expect("menu.economy.charged", Arg.string("price", "10.0"));
            expect(refundFailure ? "menu.economy.cancelled_uncertain" : "menu.economy.cancelled_refunded");
            assertThat(player.nextComponentMessage()).isNull();
        }
    }

    @Test
    void blankCommandDoesNotClaimDelivery(TestDialogs dialogs) throws IOException {
        shop("style: modern", "price: 10", "empty");
        Path path = menus.resolve("shop.yml");
        Files.writeString(path, Files.readString(path).replace(label + " empty", "  "));
        service.reload();
        open("shop");
        time.advanceTicks(4);
        dialogs.clickName(player, "Book");
        time.advanceTicks(10);
        assertThat(String.join("", dialogs.layout(player).orElseThrow().lines()))
                .contains("Deducted 10").doesNotContain("Sent command");
        assertThat(withdrawals).isEqualTo(1);
        assertThat(executed).isEmpty();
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
                    case "depositPlayer" -> {
                        deposits++;
                        if (refundFailure) yield new EconomyResponse(0, 90, EconomyResponse.ResponseType.FAILURE, "failed");
                        yield new EconomyResponse((double) arguments[1], balance.addAndGet((int) (double) arguments[1]),
                                EconomyResponse.ResponseType.SUCCESS, null);
                    }
                    case "withdrawPlayer" -> {
                        withdrawals++;
                        if (withdrawFailure) yield new EconomyResponse(0, 100, EconomyResponse.ResponseType.FAILURE, "failed");
                        yield new EconomyResponse((double) arguments[1],
                            balance.addAndGet(-(int) (double) arguments[1]), EconomyResponse.ResponseType.SUCCESS, null);
                    }
                    case "format" -> arguments[0].toString();
                    case "getName" -> "Menu reload test economy";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        server.getServicesManager().register(Economy.class, economy, vault, ServicePriority.Normal);
    }
}
