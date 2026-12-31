package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.MenuTestLog;
import com.ultikits.plugins.menu.PluginMain;
import com.ultikits.plugins.menu.config.MenuConfig;
import com.ultikits.plugins.menu.model.ButtonDefinition;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.abstracts.gui.declarative.core.BuildContext;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.Container;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.ItemDisplay;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.item.ItemRenderer;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.scheduling.TaskHandle;
import com.ultikits.ultitools.scheduling.TaskRetiredException;
import com.ultikits.ultitools.scheduling.TaskState;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.ui.chest.ChestListener;
import com.ultikits.ultitools.ui.runtime.UiRuntime;
import com.ultikits.ultitools.utils.EconomyUtils;
import io.papermc.paper.datacomponent.DataComponentTypes;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.replacer.CharsReplacer;
import me.clip.placeholderapi.replacer.Replacer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.logging.Level;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

@UltiToolsTest(value = PluginMain.class, config = @ConfigOverride(module = PluginMain.class,
        entity = MenuConfig.class, key = "click_cooldown_ms", value = "300"))
class MenuGridTest {
    private static final AtomicInteger COMMAND_IDS = new AtomicInteger();
    @Autowired
    private MenuScreens screens;
    @Autowired
    private MenuService service;
    @Autowired
    private UiService ui;
    @Autowired
    private Scheduler scheduler;
    @Autowired
    private Messages messages;
    @Autowired
    private ItemRenderer items;
    @Autowired
    private PluginMain plugin;
    private String counterLabel;
    private Economy economy;
    private final AtomicInteger deposits = new AtomicInteger();
    private boolean rejectDeposit;
    private RuntimeException depositFailure;
    private boolean nullPriceText;
    private RuntimeException formatFailure;

    @ConfigureTestBeans
    static void replaceMenuService(BeanOverrides beans) {
        beans.replace(PluginMain.class, MenuService.class, new MenuFixtures());
    }

    @BeforeEach
    void language() {
        MenuTestLog.language("auto", "en");
        deposits.set(0);
        rejectDeposit = false;
        depositFailure = null;
        nullPriceText = false;
        formatFailure = null;
        ((MenuFixtures) service).menus = Map.of();
        ((MenuFixtures) service).shown.clear();
    }

    @AfterEach
    void unregisterFixtures(ServerMock server) {
        if (economy != null) {
            server.getServicesManager().unregister(Economy.class, economy);
        }
    }

    @ParameterizedTest
    @CsvSource({"LEFT,200,4,1", "RIGHT,200,4,2", "RIGHT,300,5,1", "DOUBLE_CLICK,200,4,0"})
    void clickFilteringAndSharedCooldownUseDifferentWindows(ClickType clickType, int cooldown,
                                                             int secondSlot, int expected, ServerMock server)
            throws ReflectiveOperationException {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        var runtimeField = ui.getClass().getDeclaredField("runtime");
        runtimeField.setAccessible(true);
        var listener = new ChestListener((UiRuntime) runtimeField.get(ui), clock::get);

        AtomicInteger executions = registerCounter(server);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        menu.getButtons().put("first", button(4, false));
        menu.getButtons().put("second", button(5, false));
        int configured = plugin.getConfig(MenuConfig.class).getClickCooldownMs();
        assertThat(configured).isEqualTo(300);
        new CustomMenuGui(ui, scheduler, messages, plugin.getLogger(), player, menu, showing(menu),
                cooldown == 300 ? configured : cooldown, clock::get).open();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);
        assertThat(click(listener::onClick, player, 4, clickType).isCancelled()).isTrue();
        time.advanceTicks(3);
        assertThat(executions).hasValue(clickType == ClickType.DOUBLE_CLICK ? 0 : 1);
        clock.addAndGet(TimeUnit.MILLISECONDS.toNanos(225));
        assertThat(click(listener::onClick, player, secondSlot, clickType).isCancelled()).isTrue();
        time.advanceTicks(3);
        assertThat(executions).hasValue(expected);

        if (cooldown == 300) {
            clock.addAndGet(TimeUnit.MILLISECONDS.toNanos(75));
            click(listener::onClick, player, secondSlot, clickType);
            time.advanceTicks(3);
            assertThat(executions).hasValue(2);
        }
    }

    /**
     * UltiKits/UltiMenu#77: the grid runs an action on a later tick, so the cooldown must compare when the
     * clicks arrived, not when their actions ran. Each delay is the time a click waits for its action.
     */
    @ParameterizedTest
    @CsvSource({"200,45,0,2", "211,45,5,2", "237,45,0,2", "199,0,45,1", "160,0,45,1", "100,0,900,1"})
    void theCooldownMeasuresTheTimeBetweenArrivals(int gap, int firstDelay, int secondDelay, int expected,
                                                   ServerMock server) {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        AtomicInteger withdrawals = registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        MenuDefinition menu = menu();
        menu.getButtons().put("button", button);
        gui(player, menu, 200, clock).show();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);

        clickAt(server, player, 4, ClickType.RIGHT, clock, 0);
        clock.addAndGet(TimeUnit.MILLISECONDS.toNanos(firstDelay));
        time.advanceTicks(1);
        clickAt(server, player, 4, ClickType.RIGHT, clock, gap);
        clock.addAndGet(TimeUnit.MILLISECONDS.toNanos(secondDelay));
        time.advanceTicks(3);

        assertThat(executions).hasValue(expected);
        assertThat(withdrawals).hasValue(expected);
        assertThat(balance).hasValue(100 - 15 * expected);
    }

    @Test
    void clicksWaitingForTheSameTickKeepTheirOwnArrivalTimes(ServerMock server) {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        AtomicInteger executions = registerCounter(server);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        menu.getButtons().put("first", button(4, false));
        menu.getButtons().put("second", button(5, false));
        gui(player, menu, 200, clock).show();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);

        // A repeat 40 ms later must neither run nor move the start of the cooldown.
        clickAt(server, player, 4, ClickType.RIGHT, clock, 0);
        clickAt(server, player, 4, ClickType.RIGHT, clock, 40);
        time.advanceTicks(3);
        assertThat(executions).hasValue(1);
        clickAt(server, player, 4, ClickType.RIGHT, clock, 205);
        time.advanceTicks(3);
        assertThat(executions).hasValue(2);

        // A slow tick can hold clicks that arrived a full cooldown apart.
        clickAt(server, player, 4, ClickType.RIGHT, clock, 1000);
        clickAt(server, player, 5, ClickType.RIGHT, clock, 1210);
        time.advanceTicks(3);
        assertThat(executions).hasValue(4);
    }

    @Test
    void aLeftClickDroppedByTheGridDoesNotLendItsArrivalTimeToALaterClick(ServerMock server) {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        AtomicInteger executions = registerCounter(server);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        menu.getButtons().put("button", button(4, false));
        gui(player, menu, 200, clock).show();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);

        // The grid times its own left-click filter with the real clock, so the second click is dropped.
        clickAt(server, player, 4, ClickType.LEFT, clock, 0);
        time.advanceTicks(1);
        clickAt(server, player, 4, ClickType.LEFT, clock, 150);
        time.advanceTicks(1);
        assertThat(executions).hasValue(1);
        clickAt(server, player, 4, ClickType.RIGHT, clock, 210);
        time.advanceTicks(3);
        assertThat(executions).hasValue(2);
    }

    /**
     * A click the grid drops must not lend its time to a click that waits for the same tick: the cooldown
     * would then start early and charge again too soon, or reject a click that arrived after it.
     * {@code |} is a tick, {@code /5} another slot, and {@code ~} outlasts the grid's own left-click filter,
     * which uses the real clock.
     */
    @ParameterizedTest
    @CsvSource({
            "RIGHT@0 | RIGHT@190 DOUBLE_CLICK@205 RIGHT@235 | RIGHT@410, 2",
            "RIGHT@0 | LEFT@190 LEFT@205 RIGHT@235 | RIGHT@410, 2",
            "RIGHT@0 | RIGHT@170 DOUBLE_CLICK@190 RIGHT@210, 2",
            "LEFT@0 | RIGHT@199/5 LEFT@206 ~ LEFT@251 | RIGHT@410, 2",
            "RIGHT@0 | LEFT@195 LEFT@205, 1"})
    void droppedClicksInTheSameTickDoNotChangeWhatIsCharged(String sequence, int charges, ServerMock server)
            throws InterruptedException {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        registerCounter(server);
        AtomicInteger withdrawals = registerEconomy(server, new AtomicInteger(100));
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        for (int slot : new int[]{4, 5}) {
            ButtonDefinition button = button(slot, false);
            button.setPrice(15);
            menu.getButtons().put("button" + slot, button);
        }
        gui(player, menu, 200, clock).show();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);

        for (String step : sequence.split(" ")) {
            switch (step) {
                case "|" -> time.advanceTicks(1);
                case "~" -> Thread.sleep(260);
                default -> {
                    String[] parts = step.split("[@/]");
                    clickAt(server, player, parts.length > 2 ? Integer.parseInt(parts[2]) : 4,
                            ClickType.valueOf(parts[0]), clock, Long.parseLong(parts[1]));
                }
            }
        }
        time.advanceTicks(3);
        assertThat(withdrawals).hasValue(charges);
    }

    /** UltiKits/UltiMenu#79: a quick second click must not buy something in the menu the first one opened. */
    @ParameterizedTest
    @CsvSource({
            "open-menu, 120, 0", "open-menu, 199, 0", "open-menu, 200, 1", "open-menu, 300, 1",
            "command, 120, 0", "command, 300, 1", "command-close, 120, 0", "command-close, 300, 1",
            "reopen, 120, 0", "reopen, 300, 1"})
    void theCooldownContinuesInAMenuOpenedByAClick(String way, int gap, int purchases, ServerMock server) {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        AtomicInteger executions = registerCounter(server);
        AtomicInteger withdrawals = registerEconomy(server, new AtomicInteger(100));
        PlayerMock player = server.addPlayer();
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), MenuAccess.BASE_PERMISSION, true);
        MenuDefinition child = menu();
        child.setFileName("child");
        ButtonDefinition paid = button(4, false);
        paid.setPrice(15);
        child.getButtons().put("paid", paid);
        ((MenuFixtures) service).menus = Map.of("child", child);
        MenuDefinition parent = menu();
        ButtonDefinition link = button(4, way.equals("command-close"));
        MenuDefinition opened = way.equals("reopen") ? parent : child;
        // /menu and open-command bindings open a menu in the command's own call, as this command does.
        String label = "openmenu" + COMMAND_IDS.incrementAndGet();
        server.getCommandMap().register("menutest", new Command(label) {
            @Override
            public boolean execute(CommandSender sender, String alias, String[] arguments) {
                gui(player, opened, 200, clock).show();
                return true;
            }
        });
        link.setPlayerCommands(way.equals("open-menu") ? List.of() : List.of(label));
        link.setOpenMenu(way.equals("open-menu") ? "child" : null);
        parent.getButtons().put("link", link);
        gui(player, parent, 200, clock).show();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);
        var before = player.getOpenInventory().getTopInventory();

        clickAt(server, player, 4, ClickType.RIGHT, clock, 0);
        time.advanceTicks(5);
        assertThat(player.getOpenInventory().getTopInventory()).isNotSameAs(before);
        assertThat(withdrawals).hasValue(0);
        if (way.equals("reopen")) {
            link.setPrice(15);
        }
        clickAt(server, player, 4, ClickType.RIGHT, clock, gap);
        time.advanceTicks(5);
        assertThat(withdrawals).hasValue(purchases);
        if (!way.equals("reopen")) {
            assertThat(executions).hasValue(purchases);
            // The ignored click does not extend the cooldown.
            clickAt(server, player, 4, ClickType.RIGHT, clock, gap + 200);
            time.advanceTicks(5);
            assertThat(withdrawals).hasValue(purchases + 1);
        }
    }

    /** The parent can still accept a click after the command opened the child and before the child shows. */
    @Test
    void aClickInTheParentWhileTheChildIsOpeningCountsInTheChild(ServerMock server) {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        AtomicInteger executions = registerCounter(server);
        AtomicInteger withdrawals = registerEconomy(server, new AtomicInteger(100));
        PlayerMock player = server.addPlayer();
        MenuDefinition child = menu();
        child.setFileName("child");
        child.setTitle("Child");
        ButtonDefinition paid = button(4, false);
        paid.setPrice(15);
        child.getButtons().put("paid", paid);
        String label = "openmenu" + COMMAND_IDS.incrementAndGet();
        server.getCommandMap().register("menutest", new Command(label) {
            @Override
            public boolean execute(CommandSender sender, String alias, String[] arguments) {
                gui(player, child, 200, clock).show();
                return true;
            }
        });
        MenuDefinition parent = menu();
        ButtonDefinition link = button(4, false);
        link.setPlayerCommands(List.of(label));
        parent.getButtons().put("link", link);
        parent.getButtons().put("other", button(5, false));
        gui(player, parent, 200, clock).show();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);

        clickAt(server, player, 4, ClickType.RIGHT, clock, 0);
        time.advanceTicks(1);
        clickAt(server, player, 5, ClickType.RIGHT, clock, 210);
        time.advanceTicks(5);
        assertThat(executions).hasValue(1);
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Child");
        clickAt(server, player, 4, ClickType.RIGHT, clock, 260);
        time.advanceTicks(5);
        assertThat(withdrawals).hasValue(0);
        clickAt(server, player, 4, ClickType.RIGHT, clock, 410);
        time.advanceTicks(5);
        assertThat(withdrawals).hasValue(1);
    }

    /** Through the module's own command and the real clock. The configured cooldown is 300 ms. */
    @ParameterizedTest
    @ValueSource(strings = {"menu child", "menu open child"})
    void theCooldownContinuesThroughTheModulesOwnCommand(String command, ServerMock server)
            throws InterruptedException {
        registerCounter(server);
        AtomicInteger withdrawals = registerEconomy(server, new AtomicInteger(100));
        PlayerMock player = server.addPlayer();
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), MenuAccess.BASE_PERMISSION, true);
        MenuDefinition child = menu();
        child.setFileName("child");
        child.setTitle("Child");
        ButtonDefinition paid = button(4, false);
        paid.setPrice(15);
        child.getButtons().put("paid", paid);
        ((MenuFixtures) service).menus = Map.of("child", child);
        MenuDefinition parent = menu();
        ButtonDefinition link = button(4, false);
        link.setPlayerCommands(List.of(command));
        parent.getButtons().put("link", link);
        screens.open(player, parent, showing(parent));
        TestTime time = new TestTime(server);
        time.advanceTicks(1);

        click(server, player, 4, ClickType.RIGHT);
        time.advanceTicks(5);
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Child");
        click(server, player, 4, ClickType.RIGHT);
        time.advanceTicks(5);
        assertThat(withdrawals).hasValue(0);
        Thread.sleep(320);
        click(server, player, 4, ClickType.RIGHT);
        time.advanceTicks(5);
        assertThat(withdrawals).hasValue(1);
    }

    @Test
    void aMenuOpenedOutsideAButtonClickStartsWithoutACooldown(ServerMock server) {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        AtomicInteger executions = registerCounter(server);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        menu.getButtons().put("button", button(4, false));
        TestTime time = new TestTime(server);
        gui(player, menu, 200, clock).show();
        time.advanceTicks(1);
        clickAt(server, player, 4, ClickType.RIGHT, clock, 0);
        time.advanceTicks(5);
        assertThat(executions).hasValue(1);

        gui(player, menu, 200, clock).show();
        time.advanceTicks(1);
        clickAt(server, player, 4, ClickType.RIGHT, clock, 120);
        time.advanceTicks(5);
        assertThat(executions).hasValue(2);
    }

    @Test
    void aMenuOpenedForAnotherPlayerDoesNotTakeTheClickersCooldown(ServerMock server) {
        AtomicLong clock = new AtomicLong(TimeUnit.SECONDS.toNanos(1));
        AtomicInteger executions = registerCounter(server);
        PlayerMock clicker = server.addPlayer();
        PlayerMock other = server.addPlayer();
        MenuDefinition target = menu();
        target.setFileName("target");
        target.getButtons().put("button", button(4, false));
        String label = "openmenu" + COMMAND_IDS.incrementAndGet();
        server.getCommandMap().register("menutest", new Command(label) {
            @Override
            public boolean execute(CommandSender sender, String alias, String[] arguments) {
                gui(other, target, 200, clock).show();
                return true;
            }
        });
        MenuDefinition menu = menu();
        ButtonDefinition opener = button(4, false);
        opener.setPlayerCommands(List.of(label));
        menu.getButtons().put("opener", opener);
        gui(clicker, menu, 200, clock).show();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);
        clickAt(server, clicker, 4, ClickType.RIGHT, clock, 0);
        time.advanceTicks(5);
        clickAt(server, other, 4, ClickType.RIGHT, clock, 120);
        time.advanceTicks(5);
        assertThat(executions).hasValue(1);
    }

    @Test
    void theArrivalListenerLivesOnlyWhileAMenuIsOpen(ServerMock server) {
        registerCounter(server);
        PlayerMock player = server.addPlayer();
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), MenuAccess.BASE_PERMISSION, true);
        MenuDefinition parent = menu();
        ButtonDefinition link = button(4, false);
        link.setOpenMenu("child");
        parent.getButtons().put("link", link);
        MenuDefinition child = menu();
        child.setFileName("child");
        ((MenuFixtures) service).menus = Map.of("child", child);
        int before = InventoryClickEvent.getHandlerList().getRegisteredListeners().length;
        TestTime time = new TestTime(server);

        screens.open(player, parent, showing(parent));
        time.advanceTicks(1);
        assertThat(InventoryClickEvent.getHandlerList().getRegisteredListeners()).hasSize(before + 1);
        click(server, player, 4, ClickType.RIGHT);
        time.advanceTicks(5);
        // The sub-menu replaced its parent, and has the only listener.
        assertThat(player.getOpenInventory().getTopInventory().getItem(4)).isNull();
        assertThat(InventoryClickEvent.getHandlerList().getRegisteredListeners()).hasSize(before + 1);
        player.closeInventory();
        time.advanceTicks(2);
        assertThat(InventoryClickEvent.getHandlerList().getRegisteredListeners()).hasSize(before);
    }

    private CustomMenuGui gui(PlayerMock player, MenuDefinition menu, int cooldown, AtomicLong clock) {
        return new CustomMenuGui(ui, scheduler, messages, plugin.getLogger(), player, menu, showing(menu), cooldown, clock::get);
    }

    /** Clicks with the clock at {@code millis} after the first second. */
    private static void clickAt(ServerMock server, PlayerMock player, int slot, ClickType type, AtomicLong clock,
                                long millis) {
        clock.set(TimeUnit.SECONDS.toNanos(1) + TimeUnit.MILLISECONDS.toNanos(millis));
        assertThat(click(server, player, slot, type).isCancelled()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void closingBeforeTheUiTickChangesWhetherTheClickRuns(boolean closeImmediately, ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        AtomicInteger withdrawals = registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        assertThat(EconomyUtils.getBalance(player)).isEqualTo(100);
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, true);
        button.setPrice(15);
        menu.getButtons().put("button", button);

        GridSession session = screens.open(player, menu, showing(menu));
        TestTime time = new TestTime(server);
        time.advanceTicks(1);
        var view = player.getOpenInventory();
        assertThat(view.getTopInventory().getItem(4).getType()).isEqualTo(Material.DIAMOND);
        assertThat(click(server, player, 4, ClickType.LEFT).isCancelled()).isTrue();
        assertThat(session.isOpen()).isTrue();
        if (closeImmediately) {
            player.closeInventory();
        }
        time.advanceTicks(1);
        assertThat(executions).hasValue(closeImmediately ? 0 : 1);
        assertThat(withdrawals).hasValue(closeImmediately ? 0 : 1);
        assertThat(EconomyUtils.getBalance(player)).isEqualTo(closeImmediately ? 100 : 85);
        assertThat(player.getOpenInventory().getTopInventory()).isNotSameAs(view.getTopInventory());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u00A0", "\u3000"})
    void commandFailureLogOmitsUnicodeSeparatedArguments(String separator, ServerMock server) {
        registerEconomy(server, new AtomicInteger(100));
        var player = server.addPlayer();
        var menu = menu();
        var button = button(4, false);
        button.setId("reward");
        button.setPrice(15);
        String label = "failmenu" + COMMAND_IDS.incrementAndGet();
        String command = label + separator + "secret";
        // MockBukkit splits only on ASCII spaces, so register the raw input to reach the throwing handler.
        registerFailingCommand(server, command);
        // Paper looks up the bare name, so the bare name must exist too (UltiKits/UltiMenu#85).
        registerFailingCommand(server, label);
        button.setConsoleCommands(List.of(command));
        menu.getButtons().put("reward", button);

        try (var log = new MenuTestLog()) {
            screens.open(player, menu, showing(menu));
            var time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(5);
            assertThat(log.messages(Level.WARNING)).singleElement().asString()
                    .contains(label).doesNotContain("secret");
        }
    }

    @ParameterizedTest
    @CsvSource({"true,false,normal", "false,false,normal", "true,true,normal", "false,true,normal",
            "true,false,refused", "true,false,throws", "true,false,submenu"})
    void paidCommandFailureRefundsOnce(boolean close, boolean partial, String scenario, ServerMock server) {
        rejectDeposit = scenario.equals("refused");
        if (scenario.equals("throws")) {
            depositFailure = new IllegalStateException("fixture economy failure");
        }
        boolean unconfirmed = rejectDeposit || depositFailure != null;
        var executions = registerCounter(server);
        var balance = new AtomicInteger(100);
        var withdrawals = registerEconomy(server, balance);
        var player = server.addPlayer();
        var menu = menu();
        var button = button(4, close);
        button.setId("reward");
        button.setPrice(15);
        String label = "failmenu" + COMMAND_IDS.incrementAndGet();
        registerFailingCommand(server, label);
        if (scenario.equals("submenu")) {
            var child = menu();
            child.setFileName("child");
            child.setTitle("Child");
            ((MenuFixtures) service).menus = Map.of("child", child);
            player.addAttachment(server.getPluginManager().getPlugin("UltiTools"))
                    .setPermission(MenuAccess.BASE_PERMISSION, true);
            button.setOpenMenu("child");
        }
        if (partial) {
            button.setConsoleCommands(List.of(label + " secret", counterLabel));
        } else {
            button.setPlayerCommands(List.of(label + " secret", counterLabel));
        }
        menu.getButtons().put("reward", button);

        try (var log = new MenuTestLog()) {
            var session = screens.open(player, menu, showing(menu));
            var time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(5);
            assertThat(withdrawals).hasValue(1);
            assertThat(deposits).hasValue(1);
            assertThat(balance).hasValue(unconfirmed ? 85 : 100);
            assertThat(executions).hasValue(partial ? 1 : 0);
            assertThat(session.isOpen()).isEqualTo(!close);
            if (scenario.equals("submenu")) {
                assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isNotEqualTo("Child");
            }
            var assertions = new MessageAssertions(messages);
            assertions.assertMessage(player, messages.key("menu.economy.charged"), Arg.string("price", "15.0"));
            assertions.assertMessage(player, messages.key(unconfirmed ? "menu.economy.refund_failed"
                    : "menu.economy.command_failed"));
            assertThat(player.nextComponentMessage()).isNull();
            assertThat(log.messages(Level.WARNING)).anySatisfy(line ->
                    assertThat(line).contains("click-grid", "reward", player.getName(), label));
            assertThat(log.messages(Level.WARNING)).allSatisfy(line ->
                    assertThat(line).doesNotContain("secret", "they left"));
        }
    }

    /**
     * UltiKits/UltiMenu#85: a command that exists and only then reports a failure keeps the price. A free
     * button is never refused, whether or not its command exists.
     */
    @ParameterizedTest
    @CsvSource({"player,true,15,en", "console,true,15,en", "player,false,15,en", "console,true,15,zh",
            "console,false,0,en", "player,true,0,en"})
    void aCommandThatReturnsFalseIsLoggedAndNotRefunded(String sender, boolean close, int price, String language,
                                                       ServerMock server) {
        MenuTestLog.language("auto", language);
        var executions = registerCounter(server);
        var balance = new AtomicInteger(100);
        registerEconomy(server, balance);
        var player = server.addPlayer();
        var menu = menu();
        String label = price > 0 ? registerUnsuccessfulCommand(server) : "nosuchcommand";
        var button = commandButton(sender, List.of(label + " secret", counterLabel), close, price);
        menu.getButtons().put("reward", button);

        try (var log = new MenuTestLog()) {
            screens.open(player, menu, showing(menu));
            var time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(5);
            assertThat(log.messages(Level.WARNING)).containsExactly(language.equals("en")
                    ? "Command " + label + " did not succeed for " + player.getName() + " in menu click-grid, button reward:"
                            + " it does not exist, its sender may not use it, or it reported a failure."
                    : "玩家 " + player.getName() + " 在菜单 click-grid 的按钮 reward 执行命令 " + label + " 未成功："
                            + "命令不存在、执行者无权使用，或命令报告失败。");
            assertThat(executions).as("the next command still runs").hasValue(1);
            assertThat(balance).hasValue(100 - price);
            assertThat(deposits).hasValue(0);
        }
    }

    /** UltiKits/UltiMenu#85: nothing is charged and nothing runs, even when only the last command is missing. */
    @ParameterizedTest
    @CsvSource({"player,true,false,en", "console,true,false,en", "player,false,false,en", "console,false,false,zh",
            "console,true,true,en", "split,true,false,en"})
    void aPaidButtonWithAMissingCommandIsRefusedBeforeTheCharge(String sender, boolean close, boolean submenu,
                                                                String language, ServerMock server) {
        MenuTestLog.language("auto", language);
        var executions = registerCounter(server);
        var balance = new AtomicInteger(100);
        var withdrawals = registerEconomy(server, balance);
        var player = server.addPlayer();
        player.setLocale(Locale.forLanguageTag(language));
        var menu = menu();
        var button = commandButton(sender, List.of(counterLabel, "nosuchcommand secret"), close, 15);
        if (submenu) {
            var child = menu();
            child.setFileName("child");
            child.setTitle("Child");
            ((MenuFixtures) service).menus = Map.of("child", child);
            player.addAttachment(server.getPluginManager().getPlugin("UltiTools"))
                    .setPermission(MenuAccess.BASE_PERMISSION, true);
            button.setOpenMenu("child");
        }
        menu.getButtons().put("reward", button);
        var working = commandButton("console", List.of(counterLabel), false, 15);
        working.setPosition(5);
        menu.getButtons().put("working", working);

        try (var log = new MenuTestLog()) {
            var clock = new AtomicLong(TimeUnit.SECONDS.toNanos(10));
            var gui = new CustomMenuGui(ui, scheduler, messages, plugin.getLogger(), player, menu, showing(menu), 300,
                    clock::get);
            var session = gui.show();
            var time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(5);

            assertThat(withdrawals).hasValue(0);
            assertThat(deposits).hasValue(0);
            assertThat(balance).hasValue(100);
            assertThat(executions).as("the command before the missing one").hasValue(0);
            assertThat(session.isOpen()).as("the menu stays open and no sub-menu opens").isTrue();
            assertThat(log.messages(Level.WARNING)).containsExactly(language.equals("en")
                    ? "Button reward in menu click-grid refused a click by " + player.getName() + ": this server has no"
                            + " command nosuchcommand. Nothing was charged and none of the button's commands ran. Check"
                            + " the spelling and capital letters, that the plugin is installed, and that the command"
                            + " has no extra / in front."
                    : "已拒绝玩家 " + player.getName() + " 点击菜单 click-grid 的按钮 reward：服务器上没有命令 nosuchcommand。"
                            + "未扣款，也没有执行该按钮的任何命令。请检查拼写和大小写、对应插件是否已安装，以及命令前是否多写了 /。");
            new MessageAssertions(messages).assertMessage(player, messages.key("menu.error.button_unavailable"));
            assertThat(player.nextComponentMessage()).isNull();

            clock.addAndGet(TimeUnit.MILLISECONDS.toNanos(301));
            click(server, player, 5, ClickType.RIGHT);
            time.advanceTicks(5);
            assertThat(executions).as("the refusal does not lock the menu").hasValue(1);
            assertThat(balance).hasValue(85);
        }
    }

    /** The name is looked up exactly as Paper dispatches it: placeholders expanded, spaces trimmed, any / kept. */
    @ParameterizedTest
    @CsvSource({"'  %s   argument',true", "menutest:%s,true", "/%s,false", "{player}%s,true", "x{player}%s,false"})
    void theCheckedNameIsTheOneThatIsDispatched(String pattern, boolean exists, ServerMock server) {
        registerCounter(server);
        var balance = new AtomicInteger(100);
        registerEconomy(server, balance);
        var player = server.addPlayer();
        server.getCommandMap().register("menutest", counterCommand(
                (player.getName() + counterLabel).toLowerCase(Locale.ROOT), new AtomicInteger()));
        player.setName(player.getName().toLowerCase(Locale.ROOT));
        var menu = menu();
        menu.getButtons().put("reward", commandButton("console", List.of(pattern.formatted(counterLabel)), false, 15));
        screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);
        click(server, player, 4, ClickType.RIGHT);
        time.advanceTicks(5);
        assertThat(balance).hasValue(exists ? 85 : 100);
    }

    /** Blank entries are not commands, whether they are written blank or a placeholder leaves nothing. */
    @ParameterizedTest
    @CsvSource({"player,true,15", "console,false,15", "console,true,0"})
    void blankEntriesAreIgnored(String sender, boolean close, int price, ServerMock server) {
        var executions = registerCounter(server);
        var balance = new AtomicInteger(100);
        var withdrawals = registerEconomy(server, balance);
        var player = server.addPlayer();
        var menu = menu();
        menu.getButtons().put("reward", commandButton(sender,
                List.of(counterLabel, "", " \u00a0", "%blank%", counterLabel), close, price));
        try (var placeholders = mockStatic(PlaceholderAPI.class); var log = new MenuTestLog()) {
            placeholders.when(() -> PlaceholderAPI.setPlaceholders(any(Player.class), anyString()))
                    .thenAnswer(call -> call.<String>getArgument(1).replace("%blank%", ""));
            screens.open(player, menu, showing(menu));
            var time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(5);
            assertThat(executions).hasValue(2);
            assertThat(withdrawals).hasValue(price > 0 ? 1 : 0);
            assertThat(deposits).hasValue(0);
            assertThat(balance).hasValue(100 - price);
            assertThat(log.messages(Level.WARNING)).isEmpty();
        }
    }

    /** A placeholder that gives another result each time must not swap the checked command for one that is missing. */
    @Test
    void aCommandNamedByAPlaceholderRunsAsChecked(ServerMock server) {
        var executions = registerCounter(server);
        var balance = new AtomicInteger(100);
        registerEconomy(server, balance);
        var player = server.addPlayer();
        var menu = menu();
        menu.getButtons().put("reward", commandButton("console", List.of("%name% argument"), false, 15));
        try (var placeholders = mockStatic(PlaceholderAPI.class); var log = new MenuTestLog()) {
            var calls = new AtomicInteger();
            placeholders.when(() -> PlaceholderAPI.setPlaceholders(any(Player.class), anyString()))
                    .thenAnswer(call -> {
                        String text = call.getArgument(1);
                        return text.contains("%name%") ? text.replace("%name%",
                                calls.getAndIncrement() == 0 ? counterLabel : "nosuchcommand") : text;
                    });
            screens.open(player, menu, showing(menu));
            var time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(5);
            assertThat(calls).hasValue(1);
            assertThat(executions).hasValue(1);
            assertThat(balance).hasValue(85);
            assertThat(log.messages(Level.WARNING)).isEmpty();
        }
    }

    /** Placeholders in the arguments can have effects of their own: a refused click must not trigger them. */
    @Test
    void theCheckDoesNotExpandArguments(ServerMock server) {
        registerCounter(server);
        registerEconomy(server, new AtomicInteger(100));
        var player = server.addPlayer();
        var menu = menu();
        menu.getButtons().put("reward", commandButton("console",
                List.of(counterLabel + " %effect%", "nosuchcommand"), false, 15));
        try (var placeholders = mockStatic(PlaceholderAPI.class)) {
            var expanded = new ArrayList<String>();
            placeholders.when(() -> PlaceholderAPI.setPlaceholders(any(Player.class), anyString()))
                    .thenAnswer(call -> {
                        expanded.add(call.getArgument(1));
                        return call.getArgument(1);
                    });
            screens.open(player, menu, showing(menu));
            var time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(5);
            assertThat(expanded).noneMatch(text -> text.contains("%effect%"));
        }
        new MessageAssertions(messages).assertMessage(player, messages.key("menu.error.button_unavailable"));
    }

    private ButtonDefinition commandButton(String sender, List<String> commands, boolean close, int price) {
        var button = button(4, close);
        button.setId("reward");
        button.setPrice(price);
        button.setPlayerCommands(switch (sender) {
            case "player" -> commands;
            case "split" -> commands.subList(0, 1);
            default -> List.of();
        });
        button.setConsoleCommands(switch (sender) {
            case "console" -> commands;
            case "split" -> commands.subList(1, commands.size());
            default -> List.of();
        });
        return button;
    }

    private static String registerUnsuccessfulCommand(ServerMock server) {
        String label = "falsemenu" + COMMAND_IDS.incrementAndGet();
        assertThat(server.getCommandMap().register("menutest", new Command(label) {
            @Override
            public boolean execute(CommandSender sender, String command, String[] arguments) {
                return false;
            }
        })).isTrue();
        return label;
    }

    @Test
    void invalidSlotsDoNotHideValidButtons(ServerMock server) {
        var player = server.addPlayer();
        var menu = menu();
        menu.getButtons().put("low", button(-1, false));
        menu.getButtons().put("valid", button(4, false));
        menu.getButtons().put("high", button(menu.getSize(), false));
        screens.open(player, menu, showing(menu));
        new TestTime(server).advanceTicks(1);
        assertThat(player.getOpenInventory().getTopInventory().getItem(4).getType()).isEqualTo(Material.DIAMOND);
    }

    @ParameterizedTest
    @CsvSource({"100,menu.economy.charged,1", "14,menu.economy.insufficient,0"})
    void formatFailureDoesNotChangeTheClickOutcome(int initialBalance, String notice, int purchases, ServerMock server) {
        var executions = registerCounter(server);
        var balance = new AtomicInteger(initialBalance);
        var withdrawals = registerEconomy(server, balance);
        formatFailure = new IllegalStateException("Cannot format price");
        var player = server.addPlayer();
        var menu = menu();
        var paid = button(4, false);
        paid.setPrice(15);
        menu.getButtons().put("paid", paid);
        screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);

        click(server, player, 4, ClickType.RIGHT);
        time.advanceTicks(3);

        assertThat(withdrawals).hasValue(purchases);
        assertThat(executions).hasValue(purchases);
        assertThat(deposits).hasValue(0);
        assertThat(balance).hasValue(initialBalance - 15 * purchases);
        new MessageAssertions(messages).assertMessage(player, messages.key(notice), Arg.string("price", "15.00"));
    }

    @Test
    void aPaidButtonThatStaysOpenChargesOnceAndRunsItsCommandsOnce(ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        AtomicInteger withdrawals = registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("button", button);

        try (var log = new MenuTestLog()) {
            GridSession session = screens.open(player, menu, showing(menu));
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            assertThat(click(server, player, 4, ClickType.RIGHT).isCancelled()).isTrue();
            assertThat(executions).hasValue(0);
            time.advanceTicks(3);
            assertThat(executions).hasValue(1);
            assertThat(withdrawals).hasValue(1);
            assertThat(deposits).hasValue(0);
            assertThat(balance).hasValue(85);
            assertThat(session.isOpen()).isTrue();
            assertThat(log.messages(Level.WARNING)).isEmpty();
        }
    }

    /**
     * Right clicks: the grid suppresses a second LEFT click on the same slot within 250 ms of wall-clock
     * time, which could otherwise carry over from an earlier test whose first player has the same id.
     *
     * <p>UltiKits/UltiMenu#50: the click is handled (and charged) on the UI tick after it arrives; the commands
     * of a button that keeps the menu open run on the player's tick after that. A player who leaves in between
     * must get the price back, and the commands must not run.
     * {@code disconnect} drives the real scheduler; the others pin each way the scheduled task can end
     * without the player: never run (the entity task is retired, or cancelled because the module unloaded),
     * or run while the player is already offline.
     */
    @ParameterizedTest
    @ValueSource(strings = {"disconnect", "retired", "cancelled", "offline-run"})
    void aPlayerWhoLeavesBeforeTheQueuedCommandsGetsTheChargeRefunded(String race, ServerMock server) {
        assertQueuedRefund(race, server, false);
    }

    @Test
    void nullPriceTextUsesTheNumericPriceInTheRefundLog(ServerMock server) {
        assertQueuedRefund("disconnect", server, true);
    }

    private void assertQueuedRefund(String race, ServerMock server, boolean nullOnRefund) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        AtomicInteger withdrawals = registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("button", button);
        List<Runnable> held = new ArrayList<>();
        Scheduler clickScheduler = switch (race) {
            case "retired" -> entityRuns(scheduler, task -> {
                held.add(task);
                return endedHandle(TaskState.RETIRED, new TaskRetiredException("fixture"));
            });
            case "cancelled" -> entityRuns(scheduler, task -> {
                held.add(task);
                return endedHandle(TaskState.CANCELLED, new java.util.concurrent.CancellationException("fixture"));
            });
            case "offline-run" -> entityRuns(scheduler, task -> {
                held.add(task);
                return scheduler.global().run(() -> { });
            });
            default -> scheduler;
        };

        try (var log = new MenuTestLog()) {
            new CustomMenuGui(ui, clickScheduler, messages, plugin.getLogger(), player, menu, showing(menu), 200).open();
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            assertThat(click(server, player, 4, ClickType.RIGHT).isCancelled()).isTrue();
            time.advanceTicks(1);
            assertThat(withdrawals).hasValue(1);
            // Even a handle that has already ended (retired or cancelled) does not refund in its own callback:
            // the deposit waits for the global scheduler's next tick.
            assertThat(deposits).hasValue(0);
            assertThat(balance).hasValue(85);
            assertThat(executions).hasValue(0);
            nullPriceText = nullOnRefund;
            assertThat(held).hasSize(race.equals("disconnect") ? 0 : 1);
            player.disconnect();
            assertThat(player.isOnline()).isFalse();
            if (race.equals("offline-run")) {
                held.getFirst().run();
            }
            time.advanceTicks(3);

            assertThat(executions).hasValue(0);
            assertThat(withdrawals).hasValue(1);
            assertThat(deposits).hasValue(1);
            assertThat(balance).hasValue(100);
            assertThat(log.messages(Level.WARNING)).containsExactly("Refunded " + (nullOnRefund ? "15.00" : "15.0") + " to " + player.getName()
                    + ": the button commands in menu click-grid did not run.");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void aMissingEconomyLeavesTheRefundUnattempted(String language, ServerMock server) {
        MenuTestLog.language(language, language);
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("button", button);

        try (var log = new MenuTestLog()) {
            screens.open(player, menu, showing(menu));
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(1);
            assertThat(balance).hasValue(85);
            server.getServicesManager().unregister(Economy.class, economy);
            economy = null;
            player.disconnect();
            time.advanceTicks(3);

            assertThat(executions).hasValue(0);
            assertThat(deposits).hasValue(0);
            assertThat(balance).hasValue(85);
            assertThat(log.messages(Level.WARNING)).containsExactly(language.equals("en")
                    ? "No economy available. Refund of 15.0 to " + player.getName() + " (menu click-grid) was not attempted."
                    : "经济系统不可用。未尝试向 " + player.getName() + " 退款 15.0（菜单 click-grid）。");
        }
    }

    @Test
    void aRefusedRefundIsLoggedAndNotRetried(ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        registerEconomy(server, balance);
        rejectDeposit = true;
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("button", button);

        try (var log = new MenuTestLog()) {
            screens.open(player, menu, showing(menu));
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(1);
            assertThat(executions).hasValue(0);
            player.disconnect();
            time.advanceTicks(3);

            assertThat(executions).hasValue(0);
            assertThat(deposits).hasValue(1);
            assertThat(balance).hasValue(85);
            assertThat(log.messages(Level.WARNING)).containsExactly("Could not refund 15.0 to " + player.getName()
                    + " (the economy refused the deposit): the button commands in menu"
                    + " click-grid did not run.");
        }
    }

    @Test
    void aFreeButtonWhosePlayerLeavesNeitherDepositsNorLogs(ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        menu.getButtons().put("button", button(4, false));

        try (var log = new MenuTestLog()) {
            screens.open(player, menu, showing(menu));
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(1);
            assertThat(executions).hasValue(0);
            player.disconnect();
            time.advanceTicks(3);

            assertThat(executions).hasValue(0);
            assertThat(deposits).hasValue(0);
            assertThat(balance).hasValue(100);
            assertThat(log.messages(Level.WARNING)).isEmpty();
        }
    }

    /**
     * Review of #51: Paper retires an entity's tasks from inside its player-list removal, where loading chunks
     * is forbidden, and a Vault deposit can fire other plugins' balance events. The retire or cancel callback
     * must therefore only hand the refund to the global scheduler, which deposits on its own tick.
     */
    @ParameterizedTest
    @ValueSource(strings = {"retired", "cancelled", "unload-before", "unload-after", "inline", "during-removal"})
    void theRefundRunsAsAGlobalTaskNotInsideTheEndedTasksCallback(String ending, ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        AtomicInteger withdrawals = registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("button", button);
        List<Runnable> global = new ArrayList<>();
        var entity = new CompletableFuture<Void>();
        var completion = new CompletableFuture<Void>();
        if (ending.equals("inline")) {
            completion.cancel(false);
        }
        Scheduler clickScheduler = stub(scheduler,
                task -> proxy(TaskHandle.class, null, (method, args) -> entity),
                task -> {
                    global.add(task);
                    return proxy(TaskHandle.class, null, (method, args) -> completion);
                });

        try (var log = new MenuTestLog()) {
            new CustomMenuGui(ui, clickScheduler, messages, plugin.getLogger(), player, menu, showing(menu), 200).open();
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(1);
            assertThat(withdrawals).hasValue(1);
            assertThat(deposits).hasValue(0);
            assertThat(balance).hasValue(85);
            if (ending.equals("cancelled") || ending.equals("unload-before")) {
                entity.cancel(false);
            } else {
                entity.completeExceptionally(new TaskRetiredException("fixture"));
            }
            assertThat(global).hasSize(1);
            if (ending.equals("during-removal")) {
                // A second retirement callback unloads the module before player removal finishes.
                completion.cancel(false);
                assertThat(deposits).hasValue(0);
                global.getFirst().run();
            }
            if (ending.equals("inline") || ending.equals("during-removal")) {
                assertThat(deposits).hasValue(0);
                assertThat(balance).hasValue(85);
                assertThat(executions).hasValue(0);
                assertThat(log.messages(Level.WARNING)).containsExactly("Manual refund required for " + player.getName()
                        + " (" + player.getUniqueId() + "), menu click-grid, amount 15.0. No deposit attempted.");
                return;
            }
            assertThat(log.messages(Level.WARNING)).isEmpty();

            if (ending.equals("unload-before")) {
                completion.cancel(false);
                assertThat(deposits).hasValue(1);
            }
            // Even a late invocation racing cancellation must not deposit twice.
            global.getFirst().run();
            if (ending.equals("unload-after")) {
                completion.cancel(false);
            } else {
                completion.complete(null);
            }
            assertThat(executions).hasValue(0);
            assertThat(deposits).hasValue(1);
            assertThat(balance).hasValue(100);
            assertThat(log.messages(Level.WARNING)).containsExactly("Refunded 15.0 to " + player.getName()
                    + ": the button commands in menu click-grid did not run.");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rejected", "cancelled"})
    void aSchedulerRejectionOrCancellationDuringUnloadRefundsAtOnce(String outcome, ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        var withdrawals = registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("button", button);
        Scheduler clickScheduler = stub(scheduler,
                task -> {
                    if (outcome.equals("rejected")) {
                        throw new java.util.concurrent.RejectedExecutionException("owner unloaded");
                    }
                    return endedHandle(TaskState.CANCELLED, new java.util.concurrent.CancellationException("unloaded"));
                },
                task -> {
                    throw new java.util.concurrent.RejectedExecutionException("owner unloaded");
                });

        try (var log = new MenuTestLog()) {
            new CustomMenuGui(ui, clickScheduler, messages, plugin.getLogger(), player, menu, showing(menu), 200).open();
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(1);

            assertThat(executions).hasValue(0);
            assertThat(withdrawals).hasValue(1);
            assertThat(deposits).hasValue(1);
            assertThat(balance).hasValue(100);
            assertThat(log.messages(Level.WARNING)).containsExactly("Refunded 15.0 to " + player.getName()
                    + ": the button commands in menu click-grid did not run.");
        }
    }

    @ParameterizedTest
    @CsvSource({"100,menu.economy.charged,1", "14,menu.economy.insufficient,0"})
    void nullPriceTextUsesTheNumericPrice(int funds, String notice, int purchases, ServerMock server) {
        var executions = registerCounter(server);
        var balance = new AtomicInteger(funds);
        var withdrawals = registerEconomy(server, balance);
        nullPriceText = true;
        var player = server.addPlayer();
        var menu = menu();
        var button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("paid", button);
        screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);

        click(server, player, 4, ClickType.RIGHT);
        time.advanceTicks(3);

        assertThat(withdrawals).hasValue(purchases);
        assertThat(executions).hasValue(purchases);
        assertThat(deposits).hasValue(0);
        assertThat(balance).hasValue(funds - 15 * purchases);
        new MessageAssertions(messages).assertMessage(player, messages.key(notice), Arg.string("price", "15.00"));
    }

    /** Review of #51: a provider that throws while depositing or formatting still leaves exactly one warning. */
    @ParameterizedTest
    @ValueSource(strings = {"deposit", "format"})
    void aThrowingEconomyDuringTheRefundIsLoggedOnceAndNotRetried(String failing, ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, false);
        button.setPrice(15);
        menu.getButtons().put("button", button);

        try (var log = new MenuTestLog()) {
            screens.open(player, menu, showing(menu));
            TestTime time = new TestTime(server);
            time.advanceTicks(1);
            click(server, player, 4, ClickType.RIGHT);
            time.advanceTicks(1);
            assertThat(balance).hasValue(85);
            var failure = new IllegalStateException("fixture economy failure");
            if (failing.equals("deposit")) {
                depositFailure = failure;
            } else {
                formatFailure = failure;
            }
            player.disconnect();
            time.advanceTicks(5);

            assertThat(executions).hasValue(0);
            assertThat(deposits).hasValue(1);
            assertThat(balance).hasValue(failing.equals("deposit") ? 85 : 100);
            String expected = failing.equals("deposit")
                    ? "Could not refund 15.0 to " + player.getName() + " (menu click-grid): the economy failed with "
                            + failure + ". Not retried."
                    // Since 7.10 the public API supplies a two-decimal fallback if formatting fails.
                    : "Refunded 15.00 to " + player.getName() + ": the button commands in menu click-grid did not run.";
            assertThat(log.messages(Level.WARNING)).containsExactly(expected);
            if (failing.equals("deposit")) assertThat(log.thrown(Level.WARNING)).containsExactly(failure);
            else assertThat(log.thrown(Level.WARNING)).doesNotContain(failure);
        }
    }

    @Test
    void buttonPermissionIsCheckedBeforeWithdrawal(ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        AtomicInteger withdrawals = registerEconomy(server, balance);
        PlayerMock player = server.addPlayer();
        MenuDefinition menu = menu();
        ButtonDefinition button = button(4, true);
        button.setPrice(15);
        button.setPermission("menutest.private");
        menu.getButtons().put("button", button);
        var session = screens.open(player, menu, showing(menu));
        TestTime time = new TestTime(server);
        time.advanceTicks(1);
        assertThat(player.hasPermission("menutest.private")).isFalse();
        assertThat(click(server, player, 4, ClickType.LEFT).isCancelled()).isTrue();
        time.advanceTicks(3);
        new MessageAssertions(messages).assertMessage(player, messages.key("menu.error.no_permission_button"));
        assertThat(withdrawals).hasValue(0);
        assertThat(EconomyUtils.getBalance(player)).isEqualTo(100);
        assertThat(executions).hasValue(0);
        assertThat(session.isOpen()).isTrue();
        assertThat(click(server, player, 10, ClickType.LEFT).isCancelled()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"false,100,false,menu.economy.unavailable", "true,14,false,menu.economy.insufficient",
            "true,100,true,menu.economy.withdraw_failed"})
    void economyRefusalsDoNotSpendOrClose(boolean provider, int initialBalance, boolean rejectWithdrawal,
                                         String refusal, ServerMock server) {
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(initialBalance);
        AtomicInteger withdrawals = provider ? registerEconomy(server, balance, rejectWithdrawal) : new AtomicInteger();
        var player = server.addPlayer();
        var menu = menu();
        var paid = button(4, true);
        paid.setPrice(15);
        menu.getButtons().put("paid", paid);
        var session = screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);
        click(server, player, 4, ClickType.LEFT);
        time.advanceTicks(3);
        var assertions = new MessageAssertions(messages);
        if (refusal.endsWith("insufficient")) {
            assertions.assertMessage(player, messages.key(refusal), Arg.string("price", "15.0"));
        } else {
            assertions.assertMessage(player, messages.key(refusal));
        }
        assertThat(withdrawals).hasValue(rejectWithdrawal ? 1 : 0);
        assertThat(balance).hasValue(initialBalance);
        assertThat(executions).hasValue(0);
        assertThat(session.isOpen()).isTrue();
    }

    @Test
    void unavailableEconomyNeverQueriesBalance(ServerMock server) {
        assertThat(EconomyUtils.isAvailable()).isFalse();
        var player = server.addPlayer();
        var menu = menu();
        var paid = button(4, true);
        paid.setPrice(15);
        menu.getButtons().put("paid", paid);
        screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);

        try (var economyCalls = mockStatic(EconomyUtils.class)) {
            economyCalls.when(EconomyUtils::isAvailable).thenReturn(false);
            assertThat(click(server, player, 4, ClickType.LEFT).isCancelled()).isTrue();
            time.advanceTicks(3);
            economyCalls.verify(EconomyUtils::isAvailable);
            economyCalls.verifyNoMoreInteractions();
        }
    }

    @ParameterizedTest
    @CsvSource({"false,true,true,menu.error.not_found", "true,false,true,menu.error.no_permission_base",
            "true,true,false,menu.error.no_permission_open", "true,true,true,open"})
    void paidNavigationResolvesAndAuthorizesTheTargetBeforeEffects(boolean targetExists, boolean base,
                                                                    boolean specific, String result,
                                                                    ServerMock server) {
        if (targetExists) {
            var child = menu();
            child.setFileName("child");
            child.setTitle("Child");
            child.setPermission("fixture.child");
            ((MenuFixtures) service).menus = Map.of("child", child);
        }
        var player = server.addPlayer();
        var permissions = player.addAttachment(server.getPluginManager().getPlugin("UltiTools"));
        permissions.setPermission(MenuAccess.BASE_PERMISSION, base);
        permissions.setPermission("fixture.child", specific);
        permissions.setPermission("fixture.parent", false);
        var menu = menu();
        menu.setPermission("fixture.parent");
        AtomicInteger executions = registerCounter(server);
        AtomicInteger balance = new AtomicInteger(100);
        AtomicInteger withdrawals = registerEconomy(server, balance);
        var paid = button(4, false);
        paid.setPermission("");
        paid.setPrice(15);
        paid.setOpenMenu("child");
        menu.getButtons().put("target", paid);
        var session = screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);
        click(server, player, 4, ClickType.LEFT);
        time.advanceTicks(3);
        boolean opened = result.equals("open");
        assertThat(withdrawals).hasValue(opened ? 1 : 0);
        assertThat(balance).hasValue(opened ? 85 : 100);
        assertThat(executions).hasValue(opened ? 1 : 0);
        assertThat(session.isOpen()).isEqualTo(!opened);
        var assertions = new MessageAssertions(messages);
        switch (result) {
            case "open" -> {
                assertions.assertMessage(player, messages.key("menu.economy.charged"), Arg.string("price", "15.0"));
                assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Child");
            }
            case "menu.error.no_permission_base" -> assertions.assertMessage(player, messages.key(result),
                    Arg.string("permission", MenuAccess.BASE_PERMISSION));
            case "menu.error.not_found" -> assertions.assertMessage(player, messages.key(result), Arg.string("menu", "child"));
            default -> assertions.assertMessage(player, messages.key(result));
        }
        assertThat(player.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "false,true"})
    void aFreeButtonNeedsNoEconomyAndMayCloseOrNavigateWithoutACommand(boolean close, boolean navigate,
                                                                       ServerMock server) {
        if (navigate) {
            var child = menu();
            child.setFileName("child");
            child.setTitle("Child");
            ((MenuFixtures) service).menus = Map.of("child", child);
        }
        var player = server.addPlayer();
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), MenuAccess.BASE_PERMISSION, true);
        var menu = menu();
        var free = button(4, close);
        free.setOpenMenu(navigate ? "child" : "");
        free.setPlayerCommands(List.of());
        free.setConsoleCommands(null);
        menu.getButtons().put("free", free);
        assertThat(EconomyUtils.isAvailable()).isFalse();
        var session = screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);
        click(server, player, 4, ClickType.LEFT);
        time.advanceTicks(3);
        assertThat(session.isOpen()).isEqualTo(!close && !navigate);
        if (navigate) {
            assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Child");
        }
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void commandsRunInOrderAfterClosingAndCanOpenAnotherMenu(ServerMock server) {
        var player = server.addPlayer();
        var menu = menu();
        var other = menu();
        other.setTitle("Other plugin screen");
        var audiences = new ArrayList<String>();
        var commandLabel = "menuclicksequence";
        var command = new Command(commandLabel) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] arguments) {
                assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).doesNotContain("Welcome");
                assertThat(arguments).containsExactly(player.getName(), player.getName());
                audiences.add(sender instanceof PlayerMock ? "player" : "console");
                if (sender instanceof PlayerMock) {
                    screens.open(player, other, showing(other));
                }
                return true;
            }
        };
        assertThat(server.getCommandMap().register("menutest", command)).isTrue();
        var button = button(4, true);
        button.setPermission("fixture.button");
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), "fixture.button", true);
        var commands = List.of(commandLabel + " {player} {player}");
        button.setPlayerCommands(commands);
        button.setConsoleCommands(commands);
        menu.getButtons().put("click", button);
        var session = screens.open(player, menu, showing(menu));
        var time = new TestTime(server);
        time.advanceTicks(1);
        click(server, player, 4, ClickType.LEFT);
        assertThat(audiences).isEmpty();
        assertThat(session.isOpen()).isTrue();
        time.advanceTicks(3);
        assertThat(audiences).containsExactly("player", "console");
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo("Other plugin screen");
    }

    @Test
    void titleExpandsThePlayerAndNullButtonsDoNotOccupySlots(ServerMock server) {
        var player = server.addPlayer("Steve");
        var menu = menu();
        menu.setTitle("&AWelcome {player}");
        var icon = button(4, false);
        icon.setName("&aTrade {player}");
        icon.setLore(List.of("&7Plain", "&oItalic", "No color", "Before &Bafter", "&x&1&2&3&4&5&6hex"));
        icon.setCustomModelData(17);
        menu.getButtons().put("rendered", icon);
        menu.getButtons().put("skipped", null);
        screens.open(player, menu, showing(menu));
        new TestTime(server).advanceTicks(1);
        var view = player.getOpenInventory();
        assertThat(LegacyConfigText.plain(view.title())).isEqualTo("Welcome Steve");
        assertThat(view.getTopInventory().getItem(4).getType()).isEqualTo(Material.DIAMOND);
        assertThat(view.getTopInventory().getContents()).filteredOn(java.util.Objects::nonNull).hasSize(1);
    }

    @Test
    void renderedIconsExpandPlaceholdersAndPreserveLegacyItalicStyles(ServerMock server) {
        var player = server.addPlayer("Steve");
        var menu = menu();
        var colored = button(4, false);
        colored.setName("&aTrade %ultimenutest_viewer%");
        colored.setLore(List.of("&7For %ultimenutest_viewer%", "&oItalic", "No color"));
        menu.getButtons().put("colored", colored);
        var plain = button(5, false);
        plain.setName("Trade");
        menu.getButtons().put("plain", plain);

        var expansion = new PlaceholderExpansion() {
            @Override
            public String getIdentifier() { return "ultimenutest"; }

            @Override
            public String getAuthor() { return "UltiMenu tests"; }

            @Override
            public String getVersion() { return "1.0.0"; }

            @Override
            public String onRequest(OfflinePlayer viewer, String parameter) {
                return "viewer".equals(parameter) ? "PAPI:" + viewer.getName() : null;
            }
        };
        var replacer = new CharsReplacer(Replacer.Closure.PERCENT);
        try (var placeholders = mockStatic(PlaceholderAPI.class)) {
            placeholders.when(() -> PlaceholderAPI.setPlaceholders(any(Player.class), anyString()))
                    .thenAnswer(invocation -> replacer.apply(invocation.getArgument(1), invocation.getArgument(0),
                            identifier -> expansion.getIdentifier().equals(identifier) ? expansion : null));
            var gui = new CustomMenuGui(ui, scheduler, messages, plugin.getLogger(), player, menu, showing(menu), 200);
            var tree = (Container) gui.build(BuildContext.root(player, "rendered_icons", 1));
            var rendered = tree.getChildren().stream().map(ItemDisplay.class::cast)
                    .collect(java.util.stream.Collectors.toMap(ItemDisplay::getSlot,
                            display -> items.render(display.getIcon(), Locale.US)));
            var name = rendered.get(4).getData(DataComponentTypes.CUSTOM_NAME);
            assertThat(LegacyConfigText.plain(name)).isEqualTo("Trade PAPI:Steve");
            assertThat(name.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);

            List<Component> lore = rendered.get(4).getData(DataComponentTypes.LORE).lines();
            assertThat(lore).extracting(LegacyConfigText::plain).containsExactly("For PAPI:Steve", "Italic", "No color");
            assertThat(lore).extracting(line -> line.decoration(TextDecoration.ITALIC))
                    .containsExactly(TextDecoration.State.FALSE, TextDecoration.State.TRUE, TextDecoration.State.TRUE);
            assertThat(rendered.get(5).getData(DataComponentTypes.CUSTOM_NAME).decoration(TextDecoration.ITALIC))
                    .isEqualTo(TextDecoration.State.NOT_SET);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void untitledMenusWithNoButtonsRenderInTheViewersLanguage(boolean nullButtons, ServerMock server) {
        var player = server.addPlayer();
        player.setLocale(nullButtons ? Locale.SIMPLIFIED_CHINESE : Locale.US);
        var menu = menu();
        menu.setTitle(null);
        if (nullButtons) {
            menu.setButtons(null);
        }
        screens.open(player, menu, showing(menu));
        new TestTime(server).advanceTicks(1);
        assertThat(LegacyConfigText.plain(player.getOpenInventory().title())).isEqualTo(nullButtons ? "菜单" : "Menu");
        assertThat(player.getOpenInventory().getTopInventory().isEmpty()).isTrue();
    }

    private static InventoryClickEvent click(ServerMock server, PlayerMock player, int slot, ClickType type) {
        return click(server.getPluginManager()::callEvent, player, slot, type);
    }

    private static InventoryClickEvent click(java.util.function.Consumer<InventoryClickEvent> dispatch,
                                             PlayerMock player, int slot, ClickType type) {
        InventoryAction action = switch (type) {
            case RIGHT -> InventoryAction.PICKUP_HALF;
            case DOUBLE_CLICK -> InventoryAction.COLLECT_TO_CURSOR;
            default -> InventoryAction.PICKUP_ALL;
        };
        var event = new InventoryClickEvent(player.getOpenInventory(), InventoryType.SlotType.CONTAINER,
                slot, type, action);
        dispatch.accept(event);
        return event;
    }

    private AtomicInteger registerEconomy(ServerMock server, AtomicInteger balance) {
        return registerEconomy(server, balance, false);
    }

    private AtomicInteger registerEconomy(ServerMock server, AtomicInteger balance, boolean rejectWithdrawal) {
        AtomicInteger withdrawals = new AtomicInteger();
        Plugin vault = server.getPluginManager().getPlugin("Vault");
        if (vault == null) {
            vault = MockBukkit.createMockPlugin("Vault");
        }
        economy = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(),
                new Class<?>[]{Economy.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getBalance" -> (double) balance.get();
                    case "has" -> balance.get() >= (double) arguments[1];
                    case "withdrawPlayer" -> {
                        withdrawals.incrementAndGet();
                        double amount = (double) arguments[1];
                        if (rejectWithdrawal) {
                            yield new EconomyResponse(0, balance.get(), EconomyResponse.ResponseType.FAILURE, "fixture");
                        }
                        yield new EconomyResponse(amount, balance.addAndGet(-(int) amount),
                                EconomyResponse.ResponseType.SUCCESS, null);
                    }
                    case "depositPlayer" -> {
                        deposits.incrementAndGet();
                        if (depositFailure != null) {
                            throw depositFailure;
                        }
                        double amount = (double) arguments[1];
                        if (rejectDeposit) {
                            yield new EconomyResponse(0, balance.get(), EconomyResponse.ResponseType.FAILURE, "fixture");
                        }
                        yield new EconomyResponse(amount, balance.addAndGet((int) amount),
                                EconomyResponse.ResponseType.SUCCESS, null);
                    }
                    case "format" -> {
                        if (formatFailure != null) {
                            throw formatFailure;
                        }
                        yield nullPriceText ? null : arguments[0].toString();
                    }
                    case "getName" -> "Menu test economy";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        server.getServicesManager().register(Economy.class, economy, vault, ServicePriority.Normal);
        return withdrawals;
    }

    /** A scheduler whose entity contexts hand {@code run} to {@code run}; everything else reaches the real one. */
    private static Scheduler entityRuns(Scheduler real, Function<Runnable, TaskHandle> run) {
        return stub(real, run, null);
    }

    /**
     * A scheduler whose entity and global contexts hand {@code run} to the given functions (a {@code null}
     * function reaches the real context); everything else reaches the real scheduler.
     */
    private static Scheduler stub(Scheduler real, Function<Runnable, TaskHandle> entityRun,
                                  Function<Runnable, TaskHandle> globalRun) {
        return proxy(Scheduler.class, real, (method, arguments) -> {
            Function<Runnable, TaskHandle> run = switch (method.getName()) {
                case "entity" -> entityRun;
                case "global" -> globalRun;
                default -> null;
            };
            if (run == null) {
                return method.invoke(real, arguments);
            }
            TaskContext context = (TaskContext) method.invoke(real, arguments);
            return proxy(TaskContext.class, context, (contextMethod, contextArguments) ->
                    contextMethod.getName().equals("run") && contextArguments.length == 1
                            ? run.apply((Runnable) contextArguments[0])
                            : contextMethod.invoke(context, contextArguments));
        });
    }

    private static TaskHandle endedHandle(TaskState state, RuntimeException failure) {
        CompletableFuture<Void> completion = CompletableFuture.failedFuture(failure);
        return proxy(TaskHandle.class, null, (method, arguments) -> switch (method.getName()) {
            case "state" -> state;
            case "isRepeating", "cancel" -> false;
            case "completion" -> completion;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private interface Delegation {
        Object call(java.lang.reflect.Method method, Object[] arguments) throws ReflectiveOperationException;
    }

    private static <T> T proxy(Class<T> type, Object real, Delegation delegation) {
        InvocationHandler handler = (proxy, method, arguments) -> {
            if (method.getDeclaringClass() == Object.class) {
                return method.invoke(real == null ? delegation : real, arguments);
            }
            try {
                return delegation.call(method, arguments == null ? new Object[0] : arguments);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static void registerFailingCommand(ServerMock server, String label) {
        assertThat(server.getCommandMap().register("menutest", new Command(label) {
            @Override
            public boolean execute(CommandSender sender, String command, String[] arguments) {
                throw new IllegalStateException("secret");
            }
        })).isTrue();
    }

    private AtomicInteger registerCounter(ServerMock server) {
        AtomicInteger executions = new AtomicInteger();
        counterLabel = "countmenuclick" + COMMAND_IDS.incrementAndGet();
        assertThat(server.getCommandMap().register("menutest", counterCommand(counterLabel, executions))).isTrue();
        return executions;
    }

    private static Command counterCommand(String label, AtomicInteger executions) {
        return new Command(label) {
            @Override
            public boolean execute(CommandSender sender, String command, String[] arguments) {
                executions.incrementAndGet();
                return true;
            }
        };
    }

    /** The service, with this menu loaded in it: an open menu only runs its buttons while it is the loaded one. */
    private MenuService showing(MenuDefinition menu) {
        ((MenuFixtures) service).shown.put(menu.getFileName(), menu);
        return service;
    }

    private static MenuDefinition menu() {
        MenuDefinition menu = new MenuDefinition();
        menu.setFileName("click-grid");
        menu.setSize(9);
        menu.setTitle("&aWelcome {player}");
        return menu;
    }

    private ButtonDefinition button(int slot, boolean closeOnClick) {
        ButtonDefinition button = new ButtonDefinition();
        button.setItem(Material.DIAMOND);
        button.setPosition(slot);
        button.setCloseOnClick(closeOnClick);
        if (counterLabel != null) {
            button.setPlayerCommands(List.of(counterLabel));
        }
        return button;
    }

    private static final class MenuFixtures implements MenuService {
        private final Map<String, MenuDefinition> shown = new HashMap<>();
        private Map<String, MenuDefinition> menus = Map.of();

        @Override public void loadMenus() { }
        @Override public void reload() { }
        @Override public MenuDefinition getMenu(String name) { return menus.getOrDefault(name, shown.get(name)); }
        @Override public List<MenuDefinition> getAllMenus() { return List.copyOf(menus.values()); }
        @Override public List<String> getMenuNames() { return List.copyOf(menus.keySet()); }
        @Override public String getName() { return "Menu fixtures"; }
        @Override public String getAuthor() { return "UltiMenu tests"; }
        @Override public int getVersion() { return 1; }
    }
}
