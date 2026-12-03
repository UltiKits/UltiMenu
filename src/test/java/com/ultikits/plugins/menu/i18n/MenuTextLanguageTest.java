package com.ultikits.plugins.menu.i18n;

import com.ultikits.plugins.menu.MenuTestFiles;
import com.ultikits.plugins.menu.MenuTestLog;
import com.ultikits.plugins.menu.PluginMain;
import com.ultikits.plugins.menu.commands.MenuCommands;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.command.CmdExecutor;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.logging.Level;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(PluginMain.class)
class MenuTextLanguageTest {
    @Autowired
    private Messages messages;
    @Autowired
    private MenuCommands commands;
    @Autowired
    private PluginMain plugin;
    @Autowired
    private MenuService service;
    private Path menus;

    @BeforeEach
    void prepare() throws IOException {
        menus = MenuTestFiles.emptyMenus(plugin);
        MenuTestLog.language("auto", "en");
    }

    @Test
    void consoleQuickOpenRefusalAndDescriptionAreEnglish() {
        var console = new ConsoleCommandSenderMock();
        commands.onQuickOpen(console, "example");
        assertThat(LegacyConfigText.plain(console.nextComponentMessage())).isEqualTo("Only players can open menus!");
        assertThat(console.nextComponentMessage()).isNull();
        String description = MenuCommands.class.getAnnotation(CmdExecutor.class).description();
        assertThat(LegacyConfigText.plain(messages.render(messages.key(description), console)))
                .isEqualTo("Menu management command");
        assertThat(service.getName()).isEqualTo("Custom Menu");
    }

    @Test
    void helpUsesTheLocaleOfEachPlayerAndTheConsoleFallback(ServerMock server) {
        for (var locale : new Locale[]{Locale.US, Locale.SIMPLIFIED_CHINESE}) {
            var player = server.addPlayer();
            player.setOp(true);
            player.setLocale(locale);
            assertThat(server.dispatchCommand(player, "menu help")).isTrue();
            var assertions = new MessageAssertions(messages);
            var header = messages.key("menu.help.header");
            assertThat(LegacyConfigText.plain(messages.render(header, player))).isEqualTo(locale == Locale.US
                    ? "=== UltiMenu Command Help ===" : "=== UltiMenu 命令帮助 ===");
            assertions.assertMessage(player, header);
            for (var line : new String[][]{{"/menu <name>", "quick_open"}, {"/menu open <name>", "open"},
                    {"/menu list", "list"}, {"/menu reload", "reload"}}) {
                assertions.assertMessage(player, messages.key("menu.help.line"), Arg.string("usage", line[0]),
                        Arg.text("description", Text.of(messages.key("menu.help." + line[1]))));
            }
            assertThat(player.nextComponentMessage()).isNull();
        }
        var console = new ConsoleCommandSenderMock();
        assertThat(server.dispatchCommand(console, "menu help")).isTrue();
        for (var expected : new String[]{"=== UltiMenu Command Help ===", "/menu <name> - Open the named menu",
                "/menu open <name> - Open the named menu (explicit form)", "/menu list - List all available menus",
                "/menu reload - Reload the menu configuration (requires admin permission)"}) {
            assertThat(LegacyConfigText.plain(console.nextComponentMessage())).isEqualTo(expected);
        }
        assertThat(console.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            size: 10 | 菜单大小 10 无效（menu.yml），必须在 9-54 之间且为 9 的倍数
            buttons: { button: {position: 1} } | 按钮 button（menu.yml）未指定物品，已跳过
            buttons: { button: {item: NOT_A_MATERIAL} } | 按钮 button（menu.yml）的物品材质无效: NOT_A_MATERIAL，已跳过
            buttons: { button: {item: WATER} } | 按钮 button（menu.yml）的材质不是物品：WATER，已跳过
            bind-item: NOT_A_MATERIAL | menu.yml 的绑定材质未知：NOT_A_MATERIAL，已跳过物品绑定
            bind-item: WATER | menu.yml 的绑定材质不是物品：WATER，已跳过物品绑定
            """)
    void badYamlFieldLogsTheChineseDiagnostic(String field, String expected) throws IOException {
        MenuTestLog.language("auto", "zh");
        Files.writeString(menus.resolve("menu.yml"), "title: Menu\n" + field + "\n");
        try (var log = new MenuTestLog()) {
            service.reload();
            assertThat(log.messages(Level.WARNING)).containsExactly(expected);
        }
    }

    @Test
    void legacyWarningNamesTheExactFileAndKeyInChinese() throws IOException {
        MenuTestLog.language("auto", "zh");
        var fixture = Files.writeString(menus.resolve("legacy.yml"), "title: Legacy\ncommand: servermenu\n");
        try (var log = new MenuTestLog()) {
            service.reload();
            assertThat(log.messages(Level.WARNING)).singleElement().asString()
                    .contains(fixture.toString(), "'command' 已不再生效", "open-command");
            assertThat(log.messages(Level.INFO)).containsExactly("已加载菜单: legacy", "共加载 1 个菜单");
        }
    }

    @Test
    void missingTitleIsResolvedForTheRecipientAfterLoading(ServerMock server) throws IOException {
        MenuTestLog.language("auto", "zh");
        Files.writeString(menus.resolve("untitled.yml"), "size: 9\n");
        service.reload();
        assertThat(service.getMenu("untitled").getTitle()).isNull();
        for (var locale : new Locale[]{Locale.US, Locale.SIMPLIFIED_CHINESE}) {
            var player = server.addPlayer();
            player.setLocale(locale);
            commands.onList(player);
            var assertions = new MessageAssertions(messages);
            assertions.assertMessage(player, messages.key("menu.list.header"));
            assertions.assertMessage(player, messages.key("menu.list.entry"), Arg.string("menu", "untitled"),
                    Arg.text("title", Text.literal(Component.text(locale == Locale.US ? "Menu" : "菜单"))));
            assertThat(player.nextComponentMessage()).isNull();
        }
    }
}
