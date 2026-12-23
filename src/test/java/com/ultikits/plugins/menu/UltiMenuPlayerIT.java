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

        commandsFollowReload();
        onlinePlayerPaysOnceAndGetsTheCommands();
        playerLeavingInTheTickOfTheClickIsRefunded();
        refusedRefundIsReported();
        unloadBeforeTheCommandsDoesNotBlameThePlayer();
        // PlaceholderAPI fetches expansions in the background and logs an error for a download it cancels itself.
        server.assertNoErrors("[PlaceholderAPI] Failed to download");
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
