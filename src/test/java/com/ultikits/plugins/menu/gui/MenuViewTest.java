package com.ultikits.plugins.menu.gui;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonSerializer;
import com.ultikits.plugins.menu.*;
import com.ultikits.plugins.menu.gui.ModernMenu.Page;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.ultitools.testkit.ui.TestLayout;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import net.kyori.adventure.text.Component;
import me.clip.placeholderapi.PlaceholderAPI;
import com.ultikits.ultitools.ui.Choice;
import com.ultikits.ultitools.ui.ChoiceOption;
import com.ultikits.ultitools.ui.layout.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockStatic;

@UltiToolsTest(PluginMain.class)
class MenuViewTest {
    @Autowired PluginMain plugin;
    @Autowired MenuService menus;
    @Autowired Messages messages;
    private Path folder;
    private PlayerMock player;

    @BeforeEach
    void setup(ServerMock server) throws IOException {
        MenuTestLog.language("en", "en");
        folder = MenuTestFiles.emptyMenus(plugin);
        player = server.addPlayer("Player0123456789");
        player.setOp(true);
    }

    private Page page(String yaml) throws IOException {
        Files.writeString(folder.resolve("town.yml"), "style: modern\n" + yaml);
        menus.reload();
        return new Page(menus.getMenu("town"), 0, null, null, false);
    }

    private MenuPages check(Page page) {
        var view = new MenuView(messages, player, menus, page);
        var layout = view.layout();
        assertThat(layout.theme()).isEqualTo(Theme.DARK);
        var scope = TestLayout.scope(layout, Locale.US, text -> messages.render(text, player));
        var root = (Node.Stack<?>) view.build(scope);
        var pages = new MenuPages(scope, view);
        assertThat(root.width()).isEqualTo(288);
        assertThat(root.height()).isBetween(90, 162);
        var drawn = TestLayout.record(layout, scope);
        assertThat(drawn.lines()).noneMatch(s -> s.contains("item.minecraft.") || s.contains("block.minecraft."));
        var plain = TestLayout.plainPages(layout, scope);
        assertThat(plain).isNotEmpty();
        var choices = plain.stream().filter(Choice.class::isInstance).map(Choice.class::cast)
                .flatMap(c -> ((List<?>) c.options()).stream()).toList();
        int n = pages.rows.stream().mapToInt(row -> row.cards().size()).sum();
        assertThat(drawn.targets().stream().filter(TestLayout.Target::clickable).count())
                .isEqualTo(n + (page.parent() == null ? 0 : 1) + (pages.index > 0 ? 1 : 0)
                        + (pages.index + 1 < pages.count ? 1 : 0));
        for (var row : pages.rows) for (var card : row.cards()) {
            assertThat(choices).anyMatch(o -> o instanceof ChoiceOption<?> option
                    && scope.plain(option.label()).contains(card.action().name())
                    && card.hint().equals(option.tooltip()));
        }
        assertThat(choices.stream().filter(o -> o instanceof ChoiceOption<?> option
                && scope.plain(option.label()).equals(scope.plain(view.back))).count())
                .isEqualTo(page.parent() == null ? 0 : 1);
        int size = new GsonBuilder().registerTypeAdapter(Node.class, (JsonSerializer<Node<?>>)
                        (node, type, context) -> context.serialize(node, node.getClass()))
                .create().toJson(root).getBytes(StandardCharsets.UTF_8).length;
        System.out.println("Menu layout " + scope.plain(view.title) + " cards " + n + " bytes " + size);
        assertThat(size).isLessThan(120 * 1024);
        return pages;
    }

    private String cards(int count) {
        var yaml = new StringBuilder("buttons:\n");
        for (int i = 0; i < count; i++) yaml.append("  b" + i + ": {item: BOOK, name: Book" + i + "}\n");
        return yaml.toString();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5, 8, 20, 60})
    void packCards(int count) throws Exception {
        var page = page(cards(count));
        int total = (count + 7) / 8;
        for (int i = 0; i < total; i++) {
            var pages = check(page.at(i));
            assertThat(pages.count).isEqualTo(total);
            assertThat(pages.rows.stream().flatMap(row -> row.cards().stream()).map(c -> c.button().getId()))
                    .containsExactlyElementsOf(IntStream.range(i * 8, Math.min(count, i * 8 + 8)).mapToObj(k -> "b" + k).toList());
            assertThat(pages.rows.getLast().cards()).hasSize(count == 3 ? 3 : count % 2 == 1 ? 1 : 2);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12})
    void directTextPagesArePanels(int lines, ServerMock server, TestDialogs dialogs) throws Exception {
        page("title: Rules\ntext: |\n" + "  One line of the rules.\n".repeat(lines));
        assertThat(server.dispatchCommand(player, "menu town")).isTrue();
        new TestTime(server).advanceTicks(6);
        assertThat(dialogs.layout(player).orElseThrow().lines()).contains("One line of the rules.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "name", "lore", "hint", "section", "info", "subtitle", "text"})
    void decorationsKeepThePanel(String field, ServerMock server, TestDialogs dialogs) throws Exception {
        String styled = "'&n&o&mDecorated'";
        String yaml = switch (field) {
            case "name" -> "buttons: {a: {item: BOOK, name: " + styled + "}}";
            case "hint" -> "buttons: {a: {item: BOOK, name: Decorated, lore: [First, " + styled + "]}}";
            case "lore" -> "buttons: {a: {item: BOOK, lore: [" + styled + "]}}";
            case "section" -> "sections: {a: {title: " + styled + ", buttons: {b: {item: BOOK}}}}";
            default -> field + ": " + styled;
        };
        page(yaml);
        assertThat(server.dispatchCommand(player, "menu town")).isTrue();
        new TestTime(server).advanceTicks(6);
        assertThat(dialogs.layout(player).orElseThrow().lines()).contains("Decorated");
    }

    @Test
    void decoratedTooltipRetainsDetailsAndPlainStyle() throws Exception {
        var view = new MenuView(messages, player, menus, page(
                "buttons: {a: {item: BOOK, name: Book, lore: [First, '&a&l&oSecond']}}"));
        var original = view.cards.getFirst().hint();
        var preview = MenuPages.panel(original);
        assertThat(LegacyConfigText.plain(messages.render(preview, player)))
                .isEqualTo(LegacyConfigText.plain(messages.render(original, player))).endsWith("First\nSecond");
        var serializer = net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacyAmpersand();
        assertThat(serializer.serialize(messages.render(original, player))).contains("&oSecond");
        assertThat(serializer.serialize(messages.render(preview, player))).endsWith("&a&lSecond");
        check(view.page);
    }

    @Test
    void placeholderFormattingInModernText() throws Exception {
        try (var papi = mockStatic(PlaceholderAPI.class)) {
            papi.when(() -> PlaceholderAPI.setPlaceholders(player, "%prefix%"))
                    .thenReturn("\u00a7a[VIP] Steve");
            var current = page("""
                    title: '%prefix%'
                    subtitle: '%prefix%'
                    info: '%prefix%'
                    sections:
                      a:
                        title: '%prefix%'
                        buttons:
                          b: {item: BOOK, name: '%prefix%', lore: ['%prefix%']}
                    """);
            var view = new MenuView(messages, player, menus, current);
            var card = view.cards.getFirst();
            for (var t : List.of(view.title, view.info, view.subtitle, view.headings.get("a"), card.name(), card.lore()))
                assertThat(LegacyConfigText.plain(messages.render(t, player))).isEqualTo("[VIP] Steve");
            assertThat(card.action().name()).isEqualTo("[VIP] Steve");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void plainNavigationHasDistinctLabels(String lang) throws Exception {
        MenuTestLog.language(lang, lang);
        var view = new MenuView(messages, player, menus, page(cards(20)).at(1));
        var layout = view.layout();
        var scope = TestLayout.scope(layout, Locale.US, text -> messages.render(text, player));
        var labels = TestLayout.plainPages(layout, scope).stream().filter(Choice.class::isInstance).map(Choice.class::cast)
                .flatMap(c -> ((List<?>) c.options()).stream()).map(o -> scope.plain(((ChoiceOption<?>) o).label())).toList();
        assertThat(labels).contains(lang.equals("en") ? "Previous menu page" : "菜单上一页",
                lang.equals("en") ? "Next menu page" : "菜单下一页");
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOOK", "SHIELD"})
    void expensiveBadgesAndLinksLeaveRoomForHints(String item) throws Exception {
        String description = "Long description with extra details. ".repeat(8);
        var menu = page("scene: grove\n" + cards(16).replace("item: BOOK", "item: " + item
                + ", price: 123, custom-model-data: 17, open-menu: town, lore: ['" + description + "', more, more]"));
        var first = new Page(menu.menu(), 0, menu, null, false);
        int total = 0;
        int count = check(first).count;
        for (int i = 0; i < count; i++) {
            var rows = check(first.at(i)).rows;
            assertThat(rows).hasSize(2);
            total += rows.stream().mapToInt(row -> row.cards().size()).sum();
        }
        assertThat(total).isEqualTo(16);
    }

    @Test
    void eightDetailedTooltips() throws Exception {
        String description = "Long description with extra details. ".repeat(8);
        var yaml = cards(20).replace("item: BOOK", "item: COMPASS, price: 123, custom-model-data: 17, lore: ['"
                + description + "', '" + description + "']");
        var page = page(yaml);
        var dense = check(new Page(page.menu(), 1, page.at(0), null, false));
        assertThat(dense.count).isGreaterThan(3);
        var detailed = page(yaml.replace("COMPASS", "BOOK"));
        assertThat(check(new Page(detailed.menu(), 1, detailed.at(0), null, false)).rows).hasSizeLessThan(4);
        var standard = page(yaml.replace("COMPASS, price: 123, custom-model-data: 17", "BOOK"));
        var full = check(new Page(standard.menu(), 1, standard.at(0), null, false));
        assertThat(full.rows).hasSize(4);
    }

    @Test
    void everyLabelCanBeLong() throws Exception {
        String longName = "Long title ".repeat(50);
        var parent = page(cards(3));
        var wide = page("""
                title: "%1$s"
                subtitle: "%1$s"
                info: "%1$s"
                sections:
                  group:
                    title: "%1$s"
                    buttons:
                      ticket: {item: MAP, featured: true, name: "%1$s", lore: ["%1$s"], open-menu: town}
                      long: {item: BOOK, price: 1.7976931348623157E+308, featured: true, name: "%1$s", lore: ["%1$s"]}
                      locked: {item: BOOK, featured: true, name: "%1$s", open-menu: missing}
                      tiny: {item: MAP, price: 4.9E-324, open-menu: town, name: "%1$s"}
                """.formatted(longName));
        assertThat(wide.menu().getButtons()).hasSize(4);
        var view = new MenuView(messages, player, menus, parent.enter(wide.menu()));
        var scope = TestLayout.scope(view.layout(), Locale.US, text -> text instanceof Text.Translated
                ? Component.text(longName) : messages.render(text, player));
        for (var state : List.of(parent, parent.enter(wide.menu()), parent.enter(wide.menu()).at(1),
                page(""), page(cards(20)).at(1), new Page(wide.menu(), 0, parent, Text.plain(longName), true))) {
            var current = new MenuView(messages, player, menus, state);
            var drawn = TestLayout.record(current.layout(), scope);
            assertThat(drawn.lines()).isNotEmpty();
            if (!current.cards.isEmpty()) assertThat(drawn.targets()).anyMatch(TestLayout.Target::clickable);
        }
        var pages = check(parent.enter(wide.menu()));
        assertThat(pages.count).isEqualTo(2);
        check(parent.enter(wide.menu()).at(1));
    }

    @Test
    void longResultsCanBeReadToTheEnd() throws Exception {
        var menu = page(cards(20)).menu();
        String result = "退款结果".repeat(140) + "End";
        StringBuilder visible = new StringBuilder();
        for (int offset = 0; offset < result.length(); offset += 2) {
            var view = new MenuView(messages, player, menus, new Page(menu, 0, null, Text.plain(result), true, offset));
            var layout = view.layout();
            var scope = TestLayout.scope(layout, Locale.US, text -> messages.render(text, player));
            var drawn = TestLayout.record(layout, scope);
            drawn.lines().stream().filter(line -> !line.isEmpty() && result.contains(line)).forEach(visible::append);
            if (visible.toString().endsWith("End")) break;
            assertThat(visible.length()).isLessThan(result.length());
            assertThat(offset).isLessThan(100);
        }
        assertThat(visible.toString()).isEqualTo(result);
    }

    @Test
    void artworkAndLanguage() throws Exception {
        var gear = page("""
                title: Gear
                theme: "#93E6C8"
                scene: grove
                buttons:
                  compass: {item: COMPASS, open-menu: missing}
                  clock: {item: CLOCK}
                  head: {item: PLAYER_HEAD}
                  chest: {item: CHEST}
                  barrel: {item: BARREL}
                  tag: {item: SHIELD, custom-model-data: 17}
                """);
        assertThat(check(gear).height).isEqualTo(144);
        assertThat(check(page("title: Empty\nscene: none\n")).height).isEqualTo(108);
        var main = page("""
                title: Town
                info: "28 online"
                subtitle: "Hello {player}"
                theme: apricot
                scene: harbor
                sections:
                  event:
                    title: "Evening"
                    buttons:
                      hero: {item: MAP, featured: true, name: Market, lore: [Join], open-menu: town}
                  town:
                    title: "More"
                    buttons:
                      a: {item: BOOK, name: Rules}
                      b: {item: PAPER, name: Tickets}
                      c: {item: MAP, name: Pier}
                      d: {item: STONE, name: Mines}
                """);
        assertThat(check(main).height).isEqualTo(162);
        assertThat(main.enter(gear.menu()).enter(main.menu()).parent()).isNull();
        for (String lang : List.of("en", "zh")) {
            MenuTestLog.language(lang, lang);
            String wide = (lang.equals("en") ? "Extremely long heading " : "超级长的标题").repeat(5);
            check(page("title: '&0&l" + wide + "'\nsubtitle: '{player}'\ninfo: '" + wide + "'\n"
                    + cards(8).replace("name: Book", "lore: ['long line'], name: " + wide)));
            var shop = page("title: Supplies\ninfo: 'Balance %vault_eco_balance%'\n" +
                    cards(6).replace("item: BOOK", "item: BOOK, price: 320, lore: [Pack]"));
            check(main.enter(shop.menu()));
        }
    }

    @Test
    void textPagesAndRepeatedSectionTitles() throws Exception {
        var parent = page(cards(1));
        var paper = page("title: Rules\ntext: |\n  Heading\n  This is a rule.\n\n  Another\n  Other rule.\n\n  End\n  Goodbye.\n");
        assertThat(check(parent.enter(paper.menu())).height).isEqualTo(153);
        var longText = page("text: |\n  Rules\n  " + "Word ".repeat(120) + "\n  " + "文字，".repeat(120));
        var first = check(longText);
        assertThat(first.count).isGreaterThan(1);
        for (int i = 1; i < first.count; i++) check(longText.at(i));
        var section = page("sections:\n  one:\n    title: One\n" + cards(16).indent(4));
        for (int i = 0; i < 3; i++) assertThat(check(section.at(i)).rows.getFirst().heading()).isNotNull();
    }

    @Test
    void returnToTheSamePage(ServerMock server, TestDialogs dialogs) throws Exception {
        var time = new TestTime(server);
        Files.writeString(folder.resolve("child.yml"), "style: modern\ntitle: Child\ntext: Welcome\n");
        page(cards(12).replace("name: Book9", "name: Book9, open-menu: child"));
        assertThat(server.dispatchCommand(player, "menu town")).isTrue();
        time.advanceTicks(5);
        for (String name : List.of("Next menu page", "Book9", "Back")) {
            dialogs.clickName(player, name);
            time.advanceTicks(10);
        }
        assertThat(dialogs.layout(player).orElseThrow().lines()).contains("Book9");
    }
}
