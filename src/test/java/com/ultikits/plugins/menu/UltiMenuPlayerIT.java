package com.ultikits.plugins.menu;

import com.ultikits.ultitools.testkit.server.RealServer;
import com.ultikits.ultitools.testkit.server.UltiToolsServerTest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The packaged module with a joined player: the client's command tree, and paid clicks cut short. */
@UltiToolsServerTest(alsoInstall = {
        "target/paper-plugins/Vault.jar", "target/paper-plugins/PlaceholderAPI-2.12.3.jar",
        "target/paper-plugins/UltiMenuPaperProbe.jar"
})
class UltiMenuPlayerIT {
    private static final String CHARGED = "Account change=-15.0 accepted=true";
    private static final String[] REFUND_WORDS = {"Refunded ", "Could not refund ", "退还"};
    private static final String MARKER = "[Server] refund-marker";

    private RealServer server;

    @Test
    void reloadedCommandsReachTheClientAndInterruptedPaidClicksAreSettled(RealServer server) throws IOException {
        this.server = server;
        menu("control", "Paid control");
        menu("refund", "Refund probe");
        assertThat(server.console("menu reload")).containsAnyOf("Reloaded 3 menus", "已重新加载 3 个菜单");
        join();

        everyExampleButtonWorksOnANewServer();
        aMissingCommandIsRefusedBeforeTheCharge();
        everyKindOfExistingCommandIsPaidFor();
        aCommandThatThePlayerMayNotUseIsStillCharged();
        aCommandWrittenAsOneLineRuns();
        blankEntriesAreIgnored();
        commandsFollowReload();
        onlinePlayerPaysOnceAndGetsTheCommands();
        playerLeavingInTheTickOfTheClickIsRefunded();
        refusedRefundIsReported();
        unloadBeforeTheCommandsDoesNotBlameThePlayer();
        // PlaceholderAPI fetches expansions in the background and logs an error for a download it cancels itself.
        server.assertNoErrors("[PlaceholderAPI] Failed to download");
    }

    /** The player is not an operator, and no economy is registered yet (UltiKits/UltiMenu#84). */
    private void everyExampleButtonWorksOnANewServer() {
        clickExample(12);
        await(() -> probe("chat"), chat -> chat.contains("Help"));
        clickExample(14);
        await(() -> server.console("minecraft:effect clear MenuProbeClient minecraft:speed"),
                reply -> reply.contains("Removed effect"));
        clickExample(16);
        await(() -> probe("chat"), chat -> chat.contains("2. No cheating.") || chat.contains("2. 禁止作弊。"));
    }

    private void clickExample(int slot) {
        probe("command menu example");
        await(() -> probe("status"), status -> status.contains("- MenuProbeClient"));
        probe("chat");
        probe("click " + slot);
        await(() -> probe("status"), status -> !status.contains("- MenuProbeClient"));
    }

    /** Paper's own command table decides what exists, before the charge (UltiKits/UltiMenu#85). */
    private void aMissingCommandIsRefusedBeforeTheCharge() throws IOException {
        // The command in front of the missing one must not run either.
        var log = clickCommands(15, "say refund-marker", "nosuchcommand secret");
        assertThat(log).doesNotContain(MARKER, "Account change", "secret");
        assertThat(log.lines().filter(line -> line.contains("nosuchcommand"))).singleElement().asString()
                .containsAnyOf("Button paid in menu control refused a click by MenuProbeClient: this server has no command"
                        + " nosuchcommand.", "已拒绝玩家 MenuProbeClient 点击菜单 control 的按钮 paid：服务器上没有命令 nosuchcommand。");
        assertThat(probe("balance")).isEqualTo("balance=100.0");
        await(() -> probe("chat"), chat -> chat.contains("This button is not available right now.")
                || chat.contains("这个按钮暂时不能用"));

        // Paper matches the exact name: the free button shows that it runs neither of these, so refusing them is right.
        log = clickCommands(0, "Say refund-marker", "/say refund-marker");
        assertThat(log).doesNotContain(MARKER);
        assertUnsuccessful(log, "Say");
        assertUnsuccessful(log, "/say");
        log = clickCommands(15, "Say refund-marker", "/say refund-marker");
        assertThat(log).doesNotContain(MARKER, "Account change").containsAnyOf("no command Say, /say.", "没有命令 Say, /say。");
    }

    /** One command of every kind that Paper can dispatch. A single one taken for missing would refuse the click. */
    private void everyKindOfExistingCommandIsPaidFor() throws IOException {
        var log = clickCommands(15,
                "minecraft:time query gametime", "time query gametime", // vanilla
                "paper version", "bukkit:version Vault", "icanhasbukkit Vault", // Paper, Bukkit, a commands.yml alias
                "papi version", "placeholderapi:papi version", // a plugin
                "menuprobebrig", "menuprobealias", "ultimenupaperprobe:menuprobebrig", "MenuProbeUpper", // Brigadier
                "ul help", "menu list", "ultitools:menu list", // UltiTools and one of its modules
                "latershop", "ultimenu:latershop", // a menu's open-command
                "  say   refund-marker");
        assertThat(log).containsOnlyOnce(CHARGED).containsOnlyOnce(MARKER)
                .doesNotContain("did not succeed", "未成功", "refused a click", "已拒绝玩家");
        assertThat(probe("balance")).isEqualTo("balance=85.0");
    }

    /** The command exists, but the player has no permission for it: charged and logged, as before. */
    private void aCommandThatThePlayerMayNotUseIsStillCharged() throws IOException {
        var log = clickCommands("player", 15, "minecraft:say refund-marker", "menuprobebrig");
        assertThat(log).containsOnlyOnce(CHARGED).doesNotContain(MARKER);
        assertUnsuccessful(log, "minecraft:say");
        assertThat(probe("balance")).isEqualTo("balance=85.0");
    }

    /** UltiKits/UltiMenu#90: used to charge and run nothing. */
    private void aCommandWrittenAsOneLineRuns() throws IOException {
        assertThat(clickButton(15, "console-commands: say refund-marker"))
                .containsOnlyOnce(CHARGED).containsOnlyOnce(MARKER);
        assertThat(probe("balance")).isEqualTo("balance=85.0");
    }

    private void blankEntriesAreIgnored() throws IOException {
        var log = clickCommands(15, "say refund-marker", "", " ");
        assertThat(log).containsOnlyOnce(CHARGED).containsOnlyOnce("Account change").containsOnlyOnce(MARKER)
                .doesNotContain("[UltiTools-Menu]");
        assertThat(probe("balance")).isEqualTo("balance=85.0");
    }

    private static void assertUnsuccessful(String log, String command) {
        assertThat(log).containsAnyOf(
                "Command " + command + " did not succeed for MenuProbeClient in menu control, button paid:",
                "玩家 MenuProbeClient 在菜单 control 的按钮 paid 执行命令 " + command + " 未成功：");
    }

    private String clickCommands(int price, String... commands) throws IOException {
        return clickCommands("console", price, commands);
    }

    private String clickCommands(String sender, int price, String... commands) throws IOException {
        return clickButton(price, sender + "-commands: ['" + String.join("', '", commands) + "']");
    }

    /** Clicks a button with this commands line, and returns the log once anything it does has happened. */
    private String clickButton(int price, String commands) throws IOException {
        menu("control", "Paid control", "open-command: latershop\n");
        var file = server.directory().resolve("plugins/UltiTools/pluginConfig/UltiTools-Menu/menus/control.yml");
        Files.writeString(file, Files.readString(file).replace("price: 15", "price: " + price)
                .replace("console-commands: ['say refund-marker']", commands));
        server.console("menu reload");
        probe("economy accept");
        probe("chat");
        // Leave the open menu first: its buttons are the ones it was opened with.
        show("refund", "Refund probe");
        show("control", "Paid control");
        int start = log().length();
        probe("click");
        // Every console step takes at least one tick; the click and its commands need two.
        for (int step = 0; step < 10; step++) {
            assertThat(probe("status")).as("the menu stays open").contains("screen=Paid control");
        }
        var log = logSince(start);
        menu("control", "Paid control");
        server.console("menu reload");
        show("refund", "Refund probe");
        return log;
    }

    private void commandsFollowReload() throws IOException {
        assertThat(probe("offers menu")).isEqualTo("offers=true");
        assertThat(probe("offers latershop")).isEqualTo("offers=false");
        menu("control", "Paid control", "open-command: latershop\n");
        server.console("menu reload");
        await(() -> probe("offers latershop"), "offers=true"::equals);
        await(() -> probe("offers ultimenu:latershop"), "offers=true"::equals);
        probe("command latershop");
        await(() -> probe("status"), status -> status.contains("screen=Paid control"));

        menu("control", "Paid control");
        server.console("menu reload");
        await(() -> probe("offers latershop"), "offers=false"::equals);
        assertThat(probe("offers ultimenu:latershop")).isEqualTo("offers=false");

        // The menu opened before this reload no longer runs its buttons.
        probe("chat");
        int start = log().length();
        probe("click");
        await(() -> probe("status"), status -> !status.contains("screen=Paid control"));
        await(() -> probe("chat"), chat -> chat.contains("The menus were reloaded.") || chat.contains("菜单已重新加载"));
        assertThat(logSince(start)).doesNotContain(MARKER, "Account change");
    }

    private void onlinePlayerPaysOnceAndGetsTheCommands() throws IOException {
        probe("economy accept");
        open("control", "Paid control");
        int start = log().length();
        probe("click");
        var log = await(() -> logSince(start), text -> text.contains(MARKER));
        assertThat(log).containsOnlyOnce(CHARGED).containsOnlyOnce(MARKER).doesNotContain(REFUND_WORDS);
        assertThat(probe("balance")).isEqualTo("balance=85.0");
        assertThat(probe("status")).contains("online=true", "screen=Paid control");
    }

    private void playerLeavingInTheTickOfTheClickIsRefunded() {
        probe("economy accept");
        open("refund", "Refund probe");
        var log = clickAndLeave();
        assertThat(log).containsOnlyOnce("Account change=15.0 accepted=true");
        assertRefunded(log, "refund");
        assertThat(probe("balance")).isEqualTo("balance=100.0");
    }

    private void refusedRefundIsReported() {
        join();
        probe("economy refuse");
        open("refund", "Refund probe");
        var log = clickAndLeave();
        assertThat(log).containsOnlyOnce("Account change=15.0 accepted=false");
        assertOnlyRefundLine(log, "Could not refund 15.0 test coins to MenuProbeClient (the economy refused the deposit):"
                        + " the button commands in menu refund did not run.",
                "无法向 MenuProbeClient 退还 15.0 test coins（经济系统拒绝入账）：菜单 refund 的按钮命令未执行。");
        assertThat(probe("balance")).isEqualTo("balance=85.0");
    }

    private void unloadBeforeTheCommandsDoesNotBlameThePlayer() {
        join();
        probe("economy accept");
        open("control", "Paid control");
        probe("unload-after-charge");
        int start = log().length();
        probe("click");
        var log = await(() -> logSince(start), text -> text.contains("Unloaded with the player online=true"));
        assertThat(log).containsOnlyOnce(CHARGED).doesNotContain(MARKER);
        assertRefunded(log, "control");
        assertThat(probe("balance")).isEqualTo("balance=100.0");
    }

    private static void assertRefunded(String log, String menu) {
        assertOnlyRefundLine(log,
                "Refunded 15.0 test coins to MenuProbeClient: the button commands in menu " + menu + " did not run.",
                "已向 MenuProbeClient 退还 15.0 test coins：菜单 " + menu + " 的按钮命令未执行。");
    }

    /** The whole line, in the server's language: it states what happened and names no cause. */
    private static void assertOnlyRefundLine(String log, String english, String chinese) {
        assertThat(log.lines().filter(line -> Stream.of(REFUND_WORDS).anyMatch(line::contains)))
                .singleElement().asString().containsAnyOf("[UltiTools-Menu] " + english, "[UltiTools-Menu] " + chinese);
    }

    /** Fails unless Paper removed the player in the tick of the charge. */
    private String clickAndLeave() {
        int start = log().length();
        probe("click");
        var log = await(() -> logSince(start), text -> text.contains("Refund probe final balance="));
        assertThat(log).containsOnlyOnce(CHARGED).doesNotContain(MARKER, "Refund probe entity task ran");
        var tick = value(log, "chargeTick=");
        assertThat(value(log, "quitTick=")).as("removed in the tick of the charge").isEqualTo(tick);
        assertThat(value(log, "retiredTick=")).as("tasks retired in the tick of the charge").isEqualTo(tick);
        await(() -> probe("status"), status -> status.contains("online=false"));
        return log;
    }

    private void join() {
        probe("join");
        await(() -> probe("status"), status -> status.contains("state=PLAY") && status.contains("online=true"));
        probe("permit");
        await(() -> probe("offers menu"), "offers=true"::equals);
    }

    private void open(String menu, String title) {
        probe("command menu " + menu);
        await(() -> probe("status"), status -> status.contains("screen=" + title));
    }

    /** Like {@link #open}, but without a chat packet: Paper kicks a player who sends many commands. */
    private void show(String menu, String title) {
        probe("perform menu " + menu);
        await(() -> probe("status"), status -> status.contains("screen=" + title));
    }

    private void menu(String name, String title, String... extra) throws IOException {
        Files.writeString(server.directory().resolve(
                "plugins/UltiTools/pluginConfig/UltiTools-Menu/menus/" + name + ".yml"), """
                title: %s
                size: 9
                buttons:
                  paid:
                    item: DIAMOND
                    position: 4
                    price: 15
                    close-on-click: false
                    console-commands: ['say refund-marker']
                """.formatted(title) + String.join("", extra));
    }

    private String probe(String step) {
        var reply = server.console("menupaperprobe " + step);
        assertThat(reply).doesNotContain("probe failed");
        return reply.strip();
    }

    private String log() {
        try {
            return Files.readString(server.consoleLog());
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
    }

    private String logSince(int start) {
        return log().substring(start);
    }

    private static String value(String log, String key) {
        int start = log.indexOf(key);
        assertThat(start).as(key).isNotNegative();
        return log.substring(start + key.length()).split("\\s", 2)[0];
    }

    private static String await(Supplier<String> source, Predicate<String> expected) {
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (true) {
            var value = source.get();
            if (expected.test(value)) {
                return value;
            }
            assertThat(System.nanoTime()).as("timed out; last value: %s", value).isLessThan(deadline);
            try {
                Thread.sleep(50);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
        }
    }
}
