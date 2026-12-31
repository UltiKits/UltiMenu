package com.ultikits.plugins.menu;

import com.ultikits.ultitools.testkit.server.RealServer;
import com.ultikits.ultitools.testkit.server.UltiToolsServerTest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@UltiToolsServerTest(alsoInstall = {
        "target/paper-plugins/Vault.jar", "target/paper-plugins/PlaceholderAPI-2.12.3.jar",
        "target/paper-plugins/UltiMenuPaperProbe.jar"
})
class UltiMenuServerIT {
    @Test
    void packagedModuleLoadsAndReloadRemovesBothDynamicLabels(RealServer server) throws IOException {
        server.assertModuleLoaded("UltiTools-Menu");
        server.assertCommandRegistered("menu");
        server.assertCommandRegistered("ultitools:menu");
        assertThat(server.console("version Vault")).contains("1.7.3-b131");
        assertThat(server.console("version PlaceholderAPI")).contains("2.12.3");
        assertThat(server.console("menu help")).contains("/menu <name>", "/menu open <name>", "/menu list", "/menu reload");
        assertThat(server.console("menu example")).containsAnyOf("Only players can open menus!", "只有玩家才能打开菜单！");
        assertThat(server.console("menu open example"))
                .containsAnyOf("This command can only be performed in GAME!", "只有游戏内可以执行这个指令！");
        assertThat(server.console("menu list")).contains("example", "quick");

        var fixture = server.directory().resolve("plugins/UltiTools/pluginConfig/UltiTools-Menu/menus/fixture.yml");
        Files.writeString(fixture, """
                title: Paper smoke fixture
                size: 9
                open-command: menupaperfixture
                buttons:
                  icon:
                    item: DIAMOND
                    position: 4
                    name: '&aTrade %ultimenuprobe_value%'
                    lore: ['&7Plain', '&oItalic', 'No color', 'Before &Bafter', '&x&1&2&3&4&5&6hex']
                    custom-model-data: 17
                  vanilla:
                    item: DIAMOND
                    position: 5
                """);
        assertThat(server.console("menu reload")).containsAnyOf("Reloaded 3 menus", "已重新加载 3 个菜单");
        server.assertCommandRegistered("menupaperfixture");
        server.assertCommandRegistered("ultimenu:menupaperfixture");
        assertThat(server.console("menu list")).contains("fixture - Paper smoke fixture");
        assertThat(server.console("menupaperprobe")).contains(
                "MenuProbe PAPI:MenuProbe | charged=true | withdrawals=1 | balance=85 | ", "15.0 test coins", "icons=verified");
        for (var label : new String[]{"menupaperfixture", "ultimenu:menupaperfixture"}) {
            assertThat(server.console(label)).containsAnyOf("Only players can open menus!", "只有玩家才能打开菜单！");
        }

        Files.writeString(fixture, "title: Paper smoke fixture\nsize: \"9\"\n");
        assertThat(server.console("menu reload")).containsAnyOf("Reloaded 3 menus", "已重新加载 3 个菜单");
        // The menu still loads, with the default size (UltiKits/UltiMenu#91).
        assertThat(Files.readString(server.consoleLog())).containsAnyOf(
                "Ignoring size \"9\" in fixture.yml (expected an integer, without quotes). Using 27, so only positions 0-26 are valid",
                "忽略 fixture.yml 中的 size，值 \"9\" 应为整数，不加引号。改用 27，因此只有位置 0-26 有效");
        for (var label : new String[]{"menupaperfixture", "ultimenu:menupaperfixture"}) {
            assertThatThrownBy(() -> server.assertCommandRegistered(label)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("no registered root command label '" + label + "'");
        }
        assertThat(server.console("menu list")).contains("fixture - Paper smoke fixture");
        server.assertNoErrors();
    }
}
