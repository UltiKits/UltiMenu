package com.ultikits.plugins.menu.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.stream.Stream;

import com.ultikits.plugins.menu.MenuTestLog;
import com.ultikits.plugins.menu.PluginMain;
import com.ultikits.plugins.menu.model.ButtonDefinition;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@UltiToolsTest(PluginMain.class)
@DisplayName("MenuServiceImpl Tests")
class MenuServiceImplTest {

    @Autowired
    private PluginMain plugin;
    @Autowired
    private MenuService service;
    private MenuTestLog log;
    private File menusFolder;

    @BeforeEach
    void setUp() throws IOException {
        MenuTestLog.language("en", "en");
        menusFolder = new File(plugin.getResourceFolderPath(), "menus");
        Files.createDirectories(menusFolder.toPath());
        try (var files = Files.list(menusFolder.toPath())) {
            for (var file : files.toList()) {
                Files.delete(file);
            }
        }
        log = new MenuTestLog();
    }

    @AfterEach
    void closeLog() {
        log.close();
    }

    private MenuServiceImpl createService() {
        service.reload();
        return (MenuServiceImpl) service;
    }

    private void writeMenuYaml(String fileName, String content) throws IOException {
        File file = new File(menusFolder, fileName);
        try (FileWriter writer = new FileWriter(file)) {
            writer.write(content);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"subtitle: [bad]", "info: {bad: value}", "scene: tower", "theme: '#abcd'",
            "text: [bad]", "text: conflict", "sections: [bad]", "sections: {bad: 1}",
            "sections: {bad: {title: [bad]}}", "sections: {bad: {buttons: [bad]}}",
            "sections: {bad: {unknown: 1}}", "unknown: true"})
    void invalidModernOptionIsIsolated(String bad) throws IOException {
        writeMenuYaml("town.yml", "style: modern\nbuttons: {ok: {item: BOOK}}\n" + bad);
        var menu = createService().getMenu("town");
        assertThat(menu.isModern()).isTrue();
        assertThat(menu.getButtons()).containsOnlyKeys("ok");
        assertThat(menu.getSubtitle() + menu.getInfo() + menu.getText()).isEmpty();
        assertThat(menu.getSections().values()).allMatch(String::isEmpty);
        assertThat(menu.getTheme()).isEqualTo("snow");
        assertThat(menu.getScene()).isEqualTo("lift");
        assertThat(log.messages(Level.WARNING)).singleElement().asString()
                .contains("town.yml", bad.split(":")[0]);
    }

    @Test
    void invalidModernGroupsAndButtonKeysWarnWithPath() throws IOException {
        writeMenuYaml("town.yml", """
                style: modern
                buttons: bad
                sections:
                  area:
                    buttons:
                      book: {item: BOOK, featured: "true", unknown: bad}
                      good: {item: MAP, featured: true}
                      invalid: {item: BOOK, price: "1"}
                """);
        var buttons = createService().getMenu("town").getButtons();
        assertThat(buttons.keySet()).containsExactly("area.book", "area.good");
        assertThat(buttons.get("area.book").isFeatured()).isFalse();
        assertThat(buttons.get("area.good").isFeatured()).isTrue();
        assertThat(String.join(" ", log.messages(Level.WARNING))).contains("buttons", "area.invalid",
                "sections.area.buttons.book.featured", "sections.area.buttons.book.unknown");
    }

    @Test
    void invalidStyleUsesChestRules() throws IOException {
        writeMenuYaml("town.yml", "style: Modern\nsize: 9\nbuttons: {ok: {item: BOOK, position: 8}}");
        var menu = createService().getMenu("town");
        assertThat(menu.isModern()).isFalse();
        assertThat(menu.getButtons().get("ok").getPosition()).isEqualTo(8);
        assertThat(log.messages(Level.WARNING)).singleElement().asString().contains("style", "town.yml");
    }

    @Test
    void modernMenusIgnoreChestCoordinatesAndKeepFileOrder() throws IOException {
        writeMenuYaml("town.yml", """
                style: modern
                size: 7
                buttons:
                  z: {item: DIAMOND, position: -1}
                  a: {item: BOOK}
                sections:
                  more:
                    buttons:
                      a: {item: MAP}
                """);
        service.reload();
        assertThat(service.getMenu("town")).isNotNull();
        assertThat(service.getMenu("town").getButtons().keySet()).containsExactly("z", "a", "more.a");
    }

    @Test
    void reloadRejectsPositionsBeforeIntegerConversion() throws IOException {
        writeMenuYaml("shop.yml", """
                title: Shop
                size: 9
                buttons:
                  valid: {item: BOOK}
                  quoted: {item: PAPER, position: "27"}
                  fractional: {item: PAPER, position: -0.5}
                  overflow: {item: PAPER, position: 4294967296}
                """);
        service.reload();
        var buttons = service.getMenu("shop").getButtons();
        assertThat(buttons).containsOnlyKeys("valid");
        assertThat(buttons.get("valid").getPosition()).isZero();
        assertThat(log.messages(Level.WARNING)).contains(
                "Skipping button quoted in shop.yml with position \"27\" (expected an integer in 0-8, without quotes)",
                "Skipping button fractional in shop.yml with position -0.5 (expected an integer in 0-8, without quotes)",
                "Skipping button overflow in shop.yml with position 4294967296 (expected an integer in 0-8, without quotes)");
    }

    @Test
    void reloadSkipsInvalidPositions() throws IOException {
        writeMenuYaml("shop.yml", """
                title: Shop
                size: 9
                buttons:
                  low: {item: PAPER, position: -1}
                  first: {item: BOOK, position: 0}
                  last: {item: BOOK, position: 8}
                  high: {item: PAPER, position: 9}
                """);
        service.reload();
        assertThat(service.getMenu("shop").getButtons()).containsOnlyKeys("first", "last");
        assertThat(log.messages(Level.WARNING)).contains(
                "Skipping button low in shop.yml with position -1 (expected an integer in 0-8, without quotes)",
                "Skipping button high in shop.yml with position 9 (expected an integer in 0-8, without quotes)");
    }

    /** UltiKits/UltiMenu#87: such a price used to be read as 0, which made the button free. */
    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', delimiter = '|', value = {
            "\"500\"|\"500\"", "$500|\"$500\"", "'1,000'|\"1,000\"", "1,000|\"1,000\"", "\"\"|\"\"",
            "true|true", "[500]|[500]", ".nan|NaN", ".inf|Infinity", "-.inf|-Infinity"})
    void aPriceThatIsNotANumberSkipsTheButton(String written, String shown) throws IOException {
        writeMenuYaml("shop.yml", """
                title: Shop
                size: 9
                buttons:
                  bad:
                    item: PAPER
                    position: 1
                    price: %s
                  good: {item: BOOK, position: 2, price: 500}
                """.formatted(written));
        service.reload();
        assertThat(service.getMenu("shop").getButtons()).containsOnlyKeys("good");
        assertThat(log.messages(Level.WARNING)).containsExactly("Skipping button bad in shop.yml with price " + shown
                + " (expected a plain number, without quotes, currency signs or thousands separators)");
    }

    /** UltiKits/UltiMenu#91: the default is still used, but no longer without a word. */
    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', delimiter = '|', value = {"\"54\"|\"54\"", "true|true", "[54]|[54]", "\"\"|\"\""})
    void aSizeOfAnotherTypeIsReported(String written, String shown) throws IOException {
        writeMenuYaml("shop.yml", """
                title: Shop
                size: %s
                buttons:
                  shown: {item: BOOK, position: 26}
                  hidden: {item: PAPER, position: 27}
                """.formatted(written));
        service.reload();
        assertThat(service.getMenu("shop").getSize()).isEqualTo(27);
        assertThat(service.getMenu("shop").getButtons()).containsOnlyKeys("shown");
        assertThat(log.messages(Level.WARNING)).containsExactly(
                "Ignoring size " + shown + " in shop.yml (expected an integer, without quotes)."
                        + " Using 27, so only positions 0-26 are valid",
                "Skipping button hidden in shop.yml with position 27 (expected an integer in 0-26, without quotes)");
    }

    /** UltiKits/UltiMenu#91 */
    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', delimiter = '|', value = {
            "close-on-click: \"false\"|close-on-click \"false\"|true or false, without quotes). Using true",
            "close-on-click: 0|close-on-click 0|true or false, without quotes). Using true",
            "custom-model-data: \"7\"|custom-model-data \"7\"|an integer, without quotes). Using no custom model",
            "custom-model-data: true|custom-model-data true|an integer, without quotes). Using no custom model"})
    void aButtonValueOfAnotherTypeIsReported(String line, String shown, String expected) throws IOException {
        var button = buttonWith(line);
        assertThat(button.isCloseOnClick()).isTrue();
        assertThat(button.getCustomModelData()).isZero();
        assertThat(log.messages(Level.WARNING)).containsExactly(
                "Ignoring " + shown + " of button button in shop.yml (expected " + expected);
    }

    /** UltiKits/UltiMenu#91: {@code getStringList} drops what it cannot read. */
    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', delimiter = '|', value = {
            "one line|\"one line\"|``", "12|12|``", "['A', Price: 100, 5]|{Price=100}|A;5", "{a: b}|{a=b}|``"})
    void loreOfAnotherTypeIsReported(String written, String shown, String kept) throws IOException {
        var button = buttonWith("lore: " + written);
        assertThat(button.getLore()).isEqualTo(kept.isEmpty() ? List.of() : List.of(kept.split(";")));
        assertThat(log.messages(Level.WARNING)).containsExactly("Ignoring lore " + shown + " of button button in shop.yml"
                + " (expected a list of lines). Put quotes around the whole line if it starts with &, contains a colon"
                + " followed by a space, or is a date");
    }

    /** A YAML alias can make a list contain itself. The menu still loads, whatever the warning shows. */
    @Test
    void loreThatContainsItselfDoesNotStopTheReload() throws IOException {
        assertThat(buttonWith("lore: &lines [first, [*lines]]").getLore()).containsExactly("first");
        assertThat(log.messages(Level.WARNING)).singleElement().asString()
                .startsWith("Ignoring lore ... of button button in shop.yml");
    }


    @ParameterizedTest
    @ValueSource(strings = {"close-on-click: false", "close-on-click:", "custom-model-data: 7", "custom-model-data: 7.0",
            "custom-model-data: null", "lore: ['A', 5, true, null]", "lore: []", "lore: ''", "lore:"})
    void readableButtonValuesAreNotReported(String line) throws IOException {
        buttonWith(line);
        assertThat(log.messages(Level.WARNING)).isEmpty();
    }

    private ButtonDefinition buttonWith(String line) throws IOException {
        writeMenuYaml("shop.yml", """
                title: Shop
                size: 9
                buttons:
                  button:
                    item: BOOK
                    %s
                """.formatted(line));
        service.reload();
        return service.getMenu("shop").getButtons().get("button");
    }

    private static final List<String> MENU_TEXT_KEYS = List.of("title", "permission", "bind-name", "bind-lore");
    private static final List<String> BUTTON_TEXT_KEYS = List.of("name", "permission", "open-menu");

    /** UltiKits/UltiMenu#98: the converted text is still used, but no longer without a word. */
    @ParameterizedTest
    @MethodSource
    void textOfAnotherTypeIsReportedAndStillUsed(boolean inButton, String key, String written, String shown)
            throws IOException {
        assertThat(textOf(inButton, key, written)).isEqualTo(shown);
        assertThat(log.messages(Level.WARNING)).containsExactly("Using " + key + " " + shown
                + (inButton ? " of button button" : "") + " in shop.yml as text (expected one line of text)."
                + " Put it in quotes on one line");
    }

    static Stream<Arguments> textOfAnotherTypeIsReportedAndStillUsed() {
        String date = Date.from(Instant.parse("2026-12-25T00:00:00Z")).toString();
        return textKeys(Map.of("[a, b]", "[a, b]", "{a: b}", "{a=b}", "[]", "[]", "{}", "{}", "2026-12-25", date,
                "{a.b: c, d: {e: [f]}}", "{a={b=c}, d={e=[f]}}"));
    }

    /** A YAML alias can make a list contain itself. The other menus must still load. */
    @ParameterizedTest
    @MethodSource
    void textThatContainsItselfDoesNotStopTheReload(boolean inButton, String key, String written, String shown)
            throws IOException {
        writeMenuYaml("other.yml", "size: 9\n");
        assertThat(textOf(inButton, key, written)).isEqualTo(shown);
        assertThat(service.getMenu("other")).isNotNull();
        assertThat(log.messages(Level.WARNING)).singleElement().asString().startsWith("Using " + key + " " + shown);
    }

    static Stream<Arguments> textThatContainsItselfDoesNotStopTheReload() {
        return textKeys(Map.of("&self [first, [*self]]", "...", "{a: &self [first, [*self]]}", "..."));
    }

    /** Whichever setting it is in, such a value costs only its own menu. */
    @ParameterizedTest
    @ValueSource(strings = {"bind-item: &self [a, [*self]]", "title: &self {a: *self}", "unused: &self {a: *self}",
            "buttons: {button: {item: &self [a, [*self]]}}", "buttons: &self {button: *self}"})
    void aMenuWithAValueThatContainsItselfDoesNotStopTheOthers(String line) throws IOException {
        writeMenuYaml("a.yml", "size: 9\n");
        writeMenuYaml("shop.yml", "size: 9\n" + line + "\n");
        writeMenuYaml("z.yml", "size: 9\n");
        service.reload();
        assertThat(service.getMenuNames()).containsExactlyInAnyOrder("a", "z");
        assertThat(log.messages(Level.WARNING)).containsExactly("Failed to load menu: shop.yml - its values are nested"
                + " too deeply, or a YAML alias makes one of them contain itself");
    }

    /** Controls for the two tests above; the shipped examples are checked below. */
    @ParameterizedTest
    @MethodSource
    void readableTextIsNotReported(boolean inButton, String key, String written, String read) throws IOException {
        assertThat(textOf(inButton, key, written)).isEqualTo(read.equals("unset") ? null : read);
        assertThat(log.messages(Level.WARNING)).isEmpty();
    }

    static Stream<Arguments> readableTextIsNotReported() {
        return textKeys(Map.of("plain", "plain", "'[a, b]'", "[a, b]", "12", "12", "1.5", "1.5", "true", "true",
                "''", "", "", "unset", "null", "unset"));
    }

    private static Stream<Arguments> textKeys(Map<String, String> values) {
        return Stream.of(true, false).flatMap(inButton -> (inButton ? BUTTON_TEXT_KEYS : MENU_TEXT_KEYS).stream()
                .flatMap(key -> values.entrySet().stream()
                        .map(value -> arguments(inButton, key, value.getKey(), value.getValue()))));
    }

    private String textOf(boolean inButton, String key, String written) throws IOException {
        if (inButton) {
            var button = buttonWith(key + ": " + written);
            return switch (key) {
                case "name" -> button.getName();
                case "permission" -> button.getPermission();
                default -> button.getOpenMenu();
            };
        }
        writeMenuYaml("shop.yml", "size: 9\n" + key + ": " + written + "\n");
        service.reload();
        var menu = service.getMenu("shop");
        return switch (key) {
            case "title" -> menu.getTitle();
            case "permission" -> menu.getPermission();
            case "bind-name" -> menu.getBindName();
            default -> menu.getBindLore();
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void theShippedExampleLogsNoWarning(String language) throws IOException {
        try (InputStream in = MenuServiceImplTest.class.getClassLoader()
                .getResourceAsStream("menus/" + language + "/example.yml")) {
            Files.copy(in, new File(menusFolder, "example.yml").toPath());
        }
        service.reload();
        assertThat(service.getMenu("example")).isNotNull();
        assertThat(log.messages(Level.WARNING)).isEmpty();
    }

    /** UltiKits/UltiMenu#91: these left out all buttons, or one, without a word. */
    @Test
    void buttonsThatAreNotSectionsAreReported() throws IOException {
        writeMenuYaml("list.yml", "size: 9\nbuttons: [{item: BOOK}]\n");
        writeMenuYaml("one.yml", "size: 9\nbuttons:\n  bad: DIAMOND\n  good: {item: BOOK}\n");
        writeMenuYaml("empty.yml", "size: 9\nbuttons: []\n");
        service.reload();
        assertThat(service.getMenu("list").getButtons()).isEmpty();
        assertThat(service.getMenu("empty").getButtons()).isEmpty();
        assertThat(service.getMenu("one").getButtons()).containsOnlyKeys("good");
        assertThat(log.messages(Level.WARNING)).containsExactlyInAnyOrder(
                "Ignoring buttons [{item=BOOK}] in list.yml (expected a name for each button, with its settings indented below it)",
                "Skipping button bad in one.yml with value \"DIAMOND\" (expected its settings, such as item and position,"
                        + " indented below its name)");
    }

    /** UltiKits/UltiMenu#90: one line of text used to be read as no commands at all. */
    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', delimiter = '|', value = {
            "give {player} diamond 1|give {player} diamond 1", "\"say Rules: be nice\"|say Rules: be nice",
            "[say one, 'say two', 123]|say one;say two;123", "[say one, null]|say one",
            "\"\"|``", "' '|``", "[]|``", "null|``"})
    void commandsAreAListOrOneLineOfText(String written, String expected) throws IOException {
        for (String key : List.of("player-commands", "console-commands")) {
            var button = commandButton(key, written);
            var commands = key.startsWith("player") ? button.getPlayerCommands() : button.getConsoleCommands();
            assertThat(commands).as(key).isEqualTo(expected.isEmpty() ? List.of() : List.of(expected.split(";")));
        }
        assertThat(log.messages(Level.WARNING)).isEmpty();
    }

    /** UltiKits/UltiMenu#90: anything else is reported, and its button cannot charge for nothing. */
    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', delimiter = '|', value = {
            "123", "true", "{say: hello}", "{}", "[say one, say Rules: be nice]", "[[say one]]", "\"say one\\nsay two\""})
    void commandsOfAnotherTypeSkipTheButton(String written) throws IOException {
        for (String key : List.of("player-commands", "console-commands")) {
            assertThat(commandButton(key, written)).as(key).isNull();
        }
        assertThat(log.messages(Level.WARNING)).containsExactly(
                skipped("player-commands"), skipped("console-commands"));
    }

    private static String skipped(String key) {
        return "Skipping button bad in shop.yml: " + key + " must be a list of commands or one line of text."
                + " Put quotes around a command that contains a colon followed by a space";
    }

    private ButtonDefinition commandButton(String key, String written) throws IOException {
        writeMenuYaml("shop.yml", """
                title: Shop
                size: 9
                buttons:
                  bad:
                    item: PAPER
                    position: 1
                    price: 15
                    %s: %s
                  good: {item: BOOK, position: 2, price: 500}
                """.formatted(key, written));
        service.reload();
        assertThat(service.getMenu("shop").getButtons()).containsKey("good");
        return service.getMenu("shop").getButtons().get("bad");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"price: 500|500", "price: 99.5|99.5", "price: 1e3|1000", "price: 0|0", "price:|0", "name: Free|0",
            "price: -5|-5"})
    void aNumericOrOmittedPriceKeepsTheButton(String line, double price) throws IOException {
        writeMenuYaml("shop.yml", """
                title: Shop
                size: 9
                buttons:
                  button:
                    item: BOOK
                    %s
                """.formatted(line));
        service.reload();
        assertThat(service.getMenu("shop").getButtons().get("button").getPrice()).isEqualTo(price);
        assertThat(log.messages(Level.WARNING)).isEmpty();
    }

    // ==================== Loading Tests ====================

    @Nested
    @DisplayName("Menu Loading Tests")
    class LoadingTests {

        @Test
        @DisplayName("Should load valid menu from YAML file")
        void shouldLoadValidMenu() throws IOException {
            writeMenuYaml("test.yml",
                "title: '&6Test Menu'\n" +
                "size: 27\n" +
                "buttons:\n" +
                "  btn1:\n" +
                "    item: DIAMOND\n" +
                "    position: 13\n" +
                "    name: '&bDiamond'\n"
            );

            MenuServiceImpl service = createService();

            assertThat(service.getAllMenus()).hasSize(1);
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getTitle()).isEqualTo("&6Test Menu");
            assertThat(menu.getSize()).isEqualTo(27);
            assertThat(menu.getButtons()).containsKey("btn1");
        }

        @Test
        @DisplayName("Should load multiple menus from folder")
        void shouldLoadMultipleMenus() throws IOException {
            writeMenuYaml("menu1.yml", "title: Menu 1\nsize: 9\nbuttons: {}");
            writeMenuYaml("menu2.yml", "title: Menu 2\nsize: 18\nbuttons: {}");
            writeMenuYaml("menu3.yml", "title: Menu 3\nsize: 27\nbuttons: {}");

            MenuServiceImpl service = createService();

            assertThat(service.getAllMenus()).hasSize(3);
            assertThat(service.getMenuNames()).containsExactlyInAnyOrder("menu1", "menu2", "menu3");
        }

        @Test
        @DisplayName("Should create menus folder if it does not exist")
        void shouldCreateMenusFolderIfMissing() {
            // Delete the menus folder so service creates it
            menusFolder.delete();

            createService();

            assertThat(menusFolder).exists();
            assertThat(menusFolder).isDirectory();
        }

        @Test
        @DisplayName("Should handle empty menus folder")
        void shouldHandleEmptyFolder() {
            MenuServiceImpl service = createService();
            assertThat(service.getAllMenus()).isEmpty();
        }

        @Test
        @DisplayName("Should ignore non-yml files in menus folder")
        void shouldIgnoreNonYmlFiles() throws IOException {
            writeMenuYaml("valid.yml", "title: Valid\nsize: 9\nbuttons: {}");
            new File(menusFolder, "readme.txt").createNewFile();
            new File(menusFolder, "backup.bak").createNewFile();

            MenuServiceImpl service = createService();

            assertThat(service.getAllMenus()).hasSize(1);
        }

        @Test
        @DisplayName("Should handle corrupted YAML gracefully")
        void shouldHandleCorruptedYaml() throws IOException {
            writeMenuYaml("corrupt.yml", "{{{{invalid yaml: [[[");
            writeMenuYaml("valid.yml", "title: Valid\nsize: 9\nbuttons: {}");

            MenuServiceImpl service = createService();

            // Should still load the valid menu
            assertThat(service.getAllMenus()).hasSize(1);
            assertThat(service.getMenu("valid")).isNotNull();
        }

        @Test
        @DisplayName("Should store menu names in lowercase")
        void shouldStoreLowercase() throws IOException {
            writeMenuYaml("MyMenu.yml", "title: Test\nsize: 9\nbuttons: {}");

            MenuServiceImpl service = createService();

            assertThat(service.getMenu("mymenu")).isNotNull();
            assertThat(service.getMenuNames()).contains("mymenu");
        }
    }

    // ==================== Size Validation Tests ====================

    @Nested
    @DisplayName("Size Validation Tests")
    class SizeValidationTests {

        @ParameterizedTest(name = "Should accept valid size {0}")
        @ValueSource(ints = {9, 18, 27, 36, 45, 54})
        void shouldAcceptValidSizes(int size) throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: " + size + "\nbuttons: {}"
            );

            MenuServiceImpl service = createService();

            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getSize()).isEqualTo(size);
        }

        @ParameterizedTest(name = "Should reject invalid size {0}")
        @ValueSource(ints = {0, 5, 10, 15, 55, 63, -9, 100})
        void shouldRejectInvalidSizes(int size) throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: " + size + "\nbuttons: {}"
            );

            MenuServiceImpl service = createService();

            assertThat(service.getMenu("test")).isNull();
        }

        @Test
        @DisplayName("Should default to 27 when size not specified")
        void shouldDefaultSizeTo27() throws IOException {
            writeMenuYaml("test.yml", "title: Test\nbuttons: {}");

            MenuServiceImpl service = createService();

            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getSize()).isEqualTo(27);
        }
    }

    // ==================== Button Parsing Tests ====================

    @Nested
    @DisplayName("Button Parsing Tests")
    class ButtonParsingTests {

        @Test
        @DisplayName("Should parse button with all fields")
        void shouldParseFullButton() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 27\n" +
                "buttons:\n" +
                "  mybutton:\n" +
                "    item: DIAMOND_SWORD\n" +
                "    position: 13\n" +
                "    name: '&cAwesome Sword'\n" +
                "    lore:\n" +
                "      - '&7Line 1'\n" +
                "      - '&7Line 2'\n" +
                "    player-commands:\n" +
                "      - 'spawn'\n" +
                "    console-commands:\n" +
                "      - 'give {player} diamond 1'\n" +
                "    price: 100.5\n" +
                "    close-on-click: false\n" +
                "    permission: 'vip.use'\n" +
                "    custom-model-data: 42\n"
            );

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();

            ButtonDefinition btn = menu.getButtons().get("mybutton");
            assertThat(btn).isNotNull();
            assertThat(btn.getItem().name()).isEqualTo("DIAMOND_SWORD");
            assertThat(btn.getPosition()).isEqualTo(13);
            assertThat(btn.getName()).isEqualTo("&cAwesome Sword");
            assertThat(btn.getLore()).containsExactly("&7Line 1", "&7Line 2");
            assertThat(btn.getPlayerCommands()).containsExactly("spawn");
            assertThat(btn.getConsoleCommands()).containsExactly("give {player} diamond 1");
            assertThat(btn.getPrice()).isEqualTo(100.5);
            assertThat(btn.isCloseOnClick()).isFalse();
            assertThat(btn.getPermission()).isEqualTo("vip.use");
            assertThat(btn.getCustomModelData()).isEqualTo(42);
        }

        @Test
        @DisplayName("Should skip button with no item material")
        void shouldSkipButtonWithNoItem() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 9\n" +
                "buttons:\n" +
                "  noitem:\n" +
                "    position: 0\n" +
                "    name: 'Missing'\n"
            );

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getButtons()).isEmpty();
        }

        @Test
        @DisplayName("Should skip button with invalid material")
        void shouldSkipButtonWithInvalidMaterial() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 9\n" +
                "buttons:\n" +
                "  bad:\n" +
                "    item: NOT_A_REAL_MATERIAL\n" +
                "    position: 0\n"
            );

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getButtons()).isEmpty();
        }

        @Test
        @DisplayName("Should parse material name case-insensitively")
        void shouldParseMaterialCaseInsensitive() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 9\n" +
                "buttons:\n" +
                "  btn:\n" +
                "    item: diamond_sword\n" +
                "    position: 0\n"
            );

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();

            ButtonDefinition btn = menu.getButtons().get("btn");
            assertThat(btn).isNotNull();
            assertThat(btn.getItem().name()).isEqualTo("DIAMOND_SWORD");
        }

        @Test
        @DisplayName("Should default close-on-click to true")
        void shouldDefaultCloseOnClickTrue() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 9\n" +
                "buttons:\n" +
                "  btn:\n" +
                "    item: STONE\n" +
                "    position: 0\n"
            );

            MenuServiceImpl service = createService();
            ButtonDefinition btn = service.getMenu("test").getButtons().get("btn");
            assertThat(btn.isCloseOnClick()).isTrue();
        }

        @Test
        @DisplayName("Should handle menu with no buttons section")
        void shouldHandleNoButtonsSection() throws IOException {
            writeMenuYaml("test.yml", "title: Test\nsize: 9");

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getButtons()).isEmpty();
        }
    }

    // ==================== Bind Item Parsing Tests ====================

    @Nested
    @DisplayName("Bind Item Parsing Tests")
    class BindItemTests {

        @Test
        @DisplayName("Should parse bind-item material")
        void shouldParseBindItem() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 9\n" +
                "bind-item: COMPASS\n" +
                "bind-name: '&6My Compass'\n" +
                "bind-lore: 'Right click'\n" +
                "buttons: {}"
            );

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getBindItem()).isNotNull();
            assertThat(menu.getBindItem().name()).isEqualTo("COMPASS");
            assertThat(menu.getBindName()).isEqualTo("&6My Compass");
            assertThat(menu.getBindLore()).isEqualTo("Right click");
        }

        @Test
        @DisplayName("Should ignore invalid bind-item material")
        void shouldIgnoreInvalidBindItem() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 9\n" +
                "bind-item: FAKE_MATERIAL\n" +
                "buttons: {}"
            );

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getBindItem()).isNull();
        }

        @ParameterizedTest
        @CsvSource({
                "NOT_A_REAL_MATERIAL,has invalid material,Unknown bound material",
                "WALL_TORCH,uses a material that is not an item,Bound material in test.yml is not an item",
                "AIR,uses a material that is not an item,Bound material in test.yml is not an item"
        })
        void badMaterialsWarnByReasonWithoutDiscardingValidItems(String material, String buttonReason,
                                                                 String bindReason) throws IOException {
            writeMenuYaml("test.yml", """
                    size: 9
                    bind-item: %s
                    buttons:
                      rejected:
                        item: %s
                        position: 0
                      valid:
                        item: minecraft:stone
                        position: 1
                    """.formatted(material, material));
            var menu = createService().getMenu("test");
            assertThat(menu.getBindItem()).isNull();
            assertThat(menu.getButtons()).containsOnlyKeys("valid");
            assertThat(menu.getButtons().get("valid").getItem()).isEqualTo(Material.STONE);
            assertThat(log.messages(Level.WARNING)).hasSize(2)
                    .anySatisfy(line -> assertThat(line).contains("test.yml", "rejected", material, buttonReason))
                    .anySatisfy(line -> assertThat(line).contains("test.yml", material, bindReason));
        }

        @Test
        @DisplayName("Should handle missing bind fields")
        void shouldHandleMissingBindFields() throws IOException {
            writeMenuYaml("test.yml", "title: Test\nsize: 9\nbuttons: {}");

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu).isNotNull();
            assertThat(menu.getBindItem()).isNull();
            assertThat(menu.getBindName()).isNull();
            assertThat(menu.getBindLore()).isNull();
        }
    }

    // ==================== Lookup Tests ====================

    @Nested
    @DisplayName("Menu Lookup Tests")
    class LookupTests {

        @Test
        @DisplayName("Should look up menu case-insensitively")
        void shouldLookupCaseInsensitive() throws IOException {
            writeMenuYaml("TestMenu.yml", "title: Test\nsize: 9\nbuttons: {}");

            MenuServiceImpl service = createService();

            assertThat(service.getMenu("testmenu")).isNotNull();
            assertThat(service.getMenu("TESTMENU")).isNotNull();
            assertThat(service.getMenu("TestMenu")).isNotNull();
        }

        @Test
        @DisplayName("Should return null for nonexistent menu")
        void shouldReturnNullForMissing() throws IOException {
            writeMenuYaml("existing.yml", "title: Test\nsize: 9\nbuttons: {}");

            MenuServiceImpl service = createService();

            assertThat(service.getMenu("nonexistent")).isNull();
        }

        @Test
        @DisplayName("Should return unmodifiable collection from getAllMenus")
        void shouldReturnUnmodifiableCollection() throws IOException {
            writeMenuYaml("test.yml", "title: Test\nsize: 9\nbuttons: {}");

            MenuServiceImpl service = createService();
            Collection<MenuDefinition> menus = service.getAllMenus();

            org.junit.jupiter.api.Assertions.assertThrows(
                UnsupportedOperationException.class,
                () -> menus.clear()
            );
        }
    }

    // ==================== Reload Tests ====================

    @Nested
    @DisplayName("Reload Tests")
    class ReloadTests {

        @Test
        @DisplayName("Should reload menus from disk")
        void shouldReloadFromDisk() throws IOException {
            writeMenuYaml("test.yml", "title: Original\nsize: 9\nbuttons: {}");
            MenuServiceImpl service = createService();
            assertThat(service.getMenu("test").getTitle()).isEqualTo("Original");

            // Overwrite with new content
            writeMenuYaml("test.yml", "title: Updated\nsize: 18\nbuttons: {}");
            service.reload();

            assertThat(service.getMenu("test").getTitle()).isEqualTo("Updated");
            assertThat(service.getMenu("test").getSize()).isEqualTo(18);
        }

        @Test
        @DisplayName("Should detect new menus on reload")
        void shouldDetectNewMenus() throws IOException {
            writeMenuYaml("menu1.yml", "title: Menu1\nsize: 9\nbuttons: {}");
            MenuServiceImpl service = createService();
            assertThat(service.getAllMenus()).hasSize(1);

            writeMenuYaml("menu2.yml", "title: Menu2\nsize: 9\nbuttons: {}");
            service.reload();

            assertThat(service.getAllMenus()).hasSize(2);
        }

        @Test
        @DisplayName("Should detect deleted menus on reload")
        void shouldDetectDeletedMenus() throws IOException {
            writeMenuYaml("menu1.yml", "title: Menu1\nsize: 9\nbuttons: {}");
            writeMenuYaml("menu2.yml", "title: Menu2\nsize: 9\nbuttons: {}");
            MenuServiceImpl service = createService();
            assertThat(service.getAllMenus()).hasSize(2);

            new File(menusFolder, "menu2.yml").delete();
            service.reload();

            assertThat(service.getAllMenus()).hasSize(1);
            assertThat(service.getMenu("menu1")).isNotNull();
            assertThat(service.getMenu("menu2")).isNull();
        }
    }

    // ==================== BaseService Tests ====================

    @Nested
    @DisplayName("BaseService Implementation Tests")
    class BaseServiceTests {

        @Test
        @DisplayName("Should return correct service metadata")
        void shouldReturnServiceMetadata() throws IOException {
            writeMenuYaml("test.yml", "title: Test\nsize: 9\nbuttons: {}");
            MenuServiceImpl service = createService();

            assertThat(service.getName()).isNotNull().isNotEmpty();
            assertThat(service.getResourceFolderName()).isEqualTo("menu");
            assertThat(service.getAuthor()).isEqualTo("wisdomme");
            assertThat(service.getVersion()).isEqualTo(1);
        }
    }

    // ==================== Permission Parsing Tests ====================

    @Nested
    @DisplayName("Optional Field Parsing Tests")
    class OptionalFieldTests {

        @Test
        @DisplayName("Should parse the permission field")
        void shouldParsePermission() throws IOException {
            writeMenuYaml("test.yml",
                "title: Test\nsize: 9\n" +
                "permission: 'vip.menu'\n" +
                "buttons: {}"
            );

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu.getPermission()).isEqualTo("vip.menu");
        }

        @Test
        @DisplayName("Should handle missing optional fields as null")
        void shouldHandleMissingOptionalFields() throws IOException {
            writeMenuYaml("test.yml", "title: Test\nsize: 9\nbuttons: {}");

            MenuServiceImpl service = createService();
            MenuDefinition menu = service.getMenu("test");
            assertThat(menu.getPermission()).isNull();
        }
    }

    // ==================== Removed per-menu command key (UltiKits/UltiMenu#12) ====================

    private List<String> warnings() {
        return log.messages(Level.WARNING);
    }

    /** The warnings that report a leftover top-level {@code command} key. */
    private List<String> removedCommandWarnings() {
        List<String> out = new ArrayList<>();
        for (String warning : warnings()) {
            if (warning.contains("'command'")) {
                out.add(warning);
            }
        }
        return out;
    }

    private String pathOf(String fileName) {
        return new File(menusFolder, fileName).getPath();
    }

    @Nested
    @DisplayName("Removed command key residue warning")
    class RemovedCommandKeyTests {

        @Test
        @DisplayName("A menu file that still sets command is reported, naming module, file and key")
        void reportsLeftoverCommandNamingModuleFileAndKey() throws IOException {
            writeMenuYaml("legacy.yml",
                "title: Legacy\nsize: 9\n" +
                "command: 'servermenu'\n" +
                "buttons: {}"
            );

            createService();

            List<String> reported = removedCommandWarnings();
            assertThat(reported).hasSize(1);
            String line = reported.get(0);
            assertThat(line).contains("UltiMenu");
            assertThat(line).contains("'command'");
            assertThat(line).contains(pathOf("legacy.yml"));
            // The two fragments UAT-CHECKLIST.md and FEATURES.md quote verbatim.
            assertThat(line).contains("no longer has any effect and can be deleted from the file");
            assertThat(line).contains("UltiKits/UltiMenu#12");
            // Where the job went, and where the feature itself is recorded.
            assertThat(line).contains("/menu <name>");
            assertThat(line).contains("UltiKits/UltiMenu#23");
        }

        @Test
        @DisplayName("An empty-string command value is still reported")
        void reportsEmptyStringCommand() throws IOException {
            writeMenuYaml("blank.yml", "title: Blank\nsize: 9\ncommand: ''\nbuttons: {}");

            createService();

            List<String> reported = removedCommandWarnings();
            assertThat(reported).hasSize(1);
            assertThat(reported.get(0)).contains(pathOf("blank.yml"));
        }

        @Test
        @DisplayName("The menu still loads with every other key when command is present")
        void menuStillLoadsWhenCommandIsPresent() throws IOException {
            writeMenuYaml("legacy.yml",
                "title: Legacy\nsize: 18\n" +
                "command: 'servermenu'\n" +
                "permission: 'legacy.open'\n" +
                "buttons:\n" +
                "  b:\n" +
                "    item: STONE\n"
            );

            MenuServiceImpl service = createService();

            MenuDefinition menu = service.getMenu("legacy");
            assertThat(menu).isNotNull();
            assertThat(menu.getTitle()).isEqualTo("Legacy");
            assertThat(menu.getSize()).isEqualTo(18);
            assertThat(menu.getPermission()).isEqualTo("legacy.open");
            assertThat(menu.getButtons()).containsKey("b");
        }

        @Test
        @DisplayName("A menu file without command produces no such warning")
        void noWarningWithoutCommand() throws IOException {
            writeMenuYaml("clean.yml", "title: Clean\nsize: 9\npermission: 'x'\nbuttons: {}");

            createService();

            assertThat(removedCommandWarnings()).isEmpty();
        }

        @Test
        @DisplayName("Each file is reported separately and only the files that set the key")
        void eachFileIsReportedSeparately() throws IOException {
            writeMenuYaml("first.yml", "title: A\nsize: 9\ncommand: a\nbuttons: {}");
            writeMenuYaml("second.yml", "title: B\nsize: 9\ncommand: b\nbuttons: {}");
            writeMenuYaml("third.yml", "title: C\nsize: 9\nbuttons: {}");

            createService();

            List<String> reported = removedCommandWarnings();
            assertThat(reported).hasSize(2);
            assertThat(reported).anySatisfy(line -> assertThat(line).contains(pathOf("first.yml")));
            assertThat(reported).anySatisfy(line -> assertThat(line).contains(pathOf("second.yml")));
            assertThat(reported).noneSatisfy(line -> assertThat(line).contains(pathOf("third.yml")));
        }

        @Test
        @DisplayName("A file that fails to load is still checked for the key")
        void fileThatFailsSizeValidationIsStillChecked() throws IOException {
            writeMenuYaml("broken.yml", "title: Broken\nsize: 10\ncommand: broken\nbuttons: {}");

            MenuServiceImpl service = createService();

            assertThat(service.getMenu("broken")).isNull();
            List<String> reported = removedCommandWarnings();
            assertThat(reported).hasSize(1);
            assertThat(reported.get(0)).contains(pathOf("broken.yml"));
        }

        @Test
        @DisplayName("A command key nested under a button is not the removed key")
        void nestedCommandIsNotReported() throws IOException {
            writeMenuYaml("nested.yml",
                "title: Nested\nsize: 9\n" +
                "buttons:\n" +
                "  b:\n" +
                "    item: STONE\n" +
                "    command: 'not-top-level'\n"
            );

            createService();

            assertThat(removedCommandWarnings()).isEmpty();
        }

        @Test
        @DisplayName("The warning repeats on every reload while the key stays in the file")
        void warningRepeatsOnReload() throws IOException {
            writeMenuYaml("legacy.yml", "title: Legacy\nsize: 9\ncommand: servermenu\nbuttons: {}");

            MenuServiceImpl service = createService();
            assertThat(removedCommandWarnings()).hasSize(1);

            service.reload();
            assertThat(removedCommandWarnings()).hasSize(2);
        }

        @Test
        @DisplayName("The shipped example menu does not set command")
        void shippedExampleDoesNotSetCommand() throws IOException {
            YamlConfiguration example = loadShippedExample();

            // Control: the probe reads the real shipped file (its title and bind key are there).
            assertThat(example.getString("title")).isEqualTo("Menu - {player}");
            assertThat(example.contains("bind-item")).isTrue();

            assertThat(example.contains("command")).isFalse();
        }

        @Test
        @DisplayName("A server loading only the shipped example logs no removed-key warning")
        void shippedExampleLogsNoRemovedKeyWarning() throws IOException {
            try (InputStream in = shippedExampleStream()) {
                Files.copy(in, new File(menusFolder, "example.yml").toPath());
            }

            MenuServiceImpl service = createService();

            assertThat(service.getMenu("example")).isNotNull();
            assertThat(removedCommandWarnings()).isEmpty();
        }

        private InputStream shippedExampleStream() {
            // The English example; one example per language ships since UltiKits/UltiMenu#26
            InputStream in = MenuServiceImplTest.class.getClassLoader()
                .getResourceAsStream("menus/en/example.yml");
            assertThat(in).as("shipped menus/en/example.yml on the test classpath").isNotNull();
            return in;
        }

        private YamlConfiguration loadShippedExample() throws IOException {
            try (Reader reader = new InputStreamReader(shippedExampleStream(), StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader);
            }
        }
    }

    // ==================== UltiKits/UltiMenu#26 ====================

    @Nested
    @DisplayName("the first-start example menu follows the server's language (UltiKits/UltiMenu#26)")
    class ExampleFollowsLanguage {

        private String firstStartExample(String language) throws IOException {
            return firstStartExample(language, language);
        }

        private String firstStartExample(String language, String fallback) throws IOException {
            deleteMenusFolder();
            MenuTestLog.language(language, fallback);
            createService();
            File example = new File(menusFolder, "example.yml");
            assertThat(example).as("example copied at first start").exists();
            return new String(Files.readAllBytes(example.toPath()), StandardCharsets.UTF_8);
        }

        private void deleteMenusFolder() throws IOException {
            File[] files = menusFolder.listFiles();
            if (files != null) {
                for (File file : files) {
                    Files.delete(file.toPath());
                }
            }
            Files.delete(menusFolder.toPath());
        }

        private String shipped(String resource) throws IOException {
            try (InputStream in = MenuServiceImplTest.class.getClassLoader().getResourceAsStream(resource)) {
                assertThat(in).as("%s on the test classpath", resource).isNotNull();
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        }

        @Test
        @DisplayName("language zh copies the Chinese example")
        void chinese() throws IOException {
            String copied = firstStartExample("zh");

            assertThat(copied).isEqualTo(shipped("menus/zh/example.yml"));
            assertThat(YamlConfiguration.loadConfiguration(new java.io.StringReader(copied)).getString("title"))
                    .isEqualTo("菜单 - {player}");
        }

        @Test
        @DisplayName("language en copies the English example")
        void english() throws IOException {
            String copied = firstStartExample("en");

            assertThat(copied).isEqualTo(shipped("menus/en/example.yml"));
            assertThat(YamlConfiguration.loadConfiguration(new java.io.StringReader(copied)).getString("title"))
                    .isEqualTo("Menu - {player}");
        }

        @Test
        @DisplayName("a language with no example of its own gets the English one")
        void otherLanguageFallsBackToEnglish() throws IOException {
            assertThat(firstStartExample("fr")).isEqualTo(shipped("menus/en/example.yml"));
        }

        @ParameterizedTest(name = "language {0}, fallback-language {1}: menus/{2}")
        @DisplayName("a regional language falls back to its base language before English (UltiKits/UltiMenu#83)")
        @CsvSource({"zh-CN,auto,zh", "zh_CN,auto,zh", "zh_TW,auto,zh", "auto,zh_TW,zh", "auto,zh-CN,zh",
                "en-US,auto,en", "auto,en_GB,en", "fr-CA,auto,en",
                // A concrete fallback-language is the console's language and wins over language.
                "zh-CN,en,en"})
        void regionalLanguage(String language, String fallback, String expected) throws IOException {
            assertThat(firstStartExample(language, fallback)).isEqualTo(shipped("menus/" + expected + "/example.yml"));
            assertThat(Files.readString(menusFolder.toPath().resolve("quick.yml")))
                    .isEqualTo(shipped("menus/" + expected + "/quick.yml"));
            assertThat(service.getMenu("quick").isModern()).isTrue();
            assertThat(service.getMenu("quick").getButtons().keySet()).containsExactly("help", "list", "menus");
        }

        @ParameterizedTest
        @DisplayName("every button works without another plugin or menu file (UltiKits/UltiMenu#84)")
        @ValueSource(strings = {"en", "zh"})
        void everyButtonWorksOnANewInstallation(String language) throws IOException {
            firstStartExample(language);
            var buttons = service.getMenu("example").getButtons().values();

            assertThat(buttons).hasSize(4).allSatisfy(button -> {
                assertThat(button.getOpenMenu()).as("no second menu file").isNull();
                assertThat(button.getPrice()).as("no economy plugin").isZero();
                // Only /help and the like are open to players who are not operators.
                assertThat(button.getPlayerCommands()).isSubsetOf("help");
                assertThat(button.getConsoleCommands()).allMatch(command -> command.startsWith("minecraft:"));
                assertThat(button.getName() + button.getLore()).as("no PlaceholderAPI").doesNotContain("%");
            });
            assertThat(log.messages(Level.WARNING)).isEmpty();
        }

        @Test
        void existingExampleKeepsItsCustomTitle() throws IOException {
            MenuTestLog.language("en", "en");
            String original = "title: '&6&lMy Shop &r&7- {player}'\nsize: 9\nbuttons: {}\n";
            writeMenuYaml("example.yml", original);

            createService();

            assertThat(Files.readString(new File(menusFolder, "example.yml").toPath())).isEqualTo(original);
            assertThat(service.getMenu("example").getTitle()).isEqualTo("&6&lMy Shop &r&7- {player}");
        }

        @Test
        @DisplayName("an existing menus folder is left alone")
        void existingFolderIsLeftAlone() throws IOException {
            MenuTestLog.language("zh", "zh");
            writeMenuYaml("own.yml", "title: Mine\nsize: 9\nbuttons: {}\n");

            createService();

            assertThat(new File(menusFolder, "example.yml")).doesNotExist();
            assertThat(new File(menusFolder, "quick.yml")).doesNotExist();
        }

        @Test
        @DisplayName("both examples define the same menu: same size, bound item, buttons, positions and commands")
        void examplesMatchInEverythingButText() throws IOException {
            YamlConfiguration en = YamlConfiguration.loadConfiguration(new java.io.StringReader(shipped("menus/en/example.yml")));
            YamlConfiguration zh = YamlConfiguration.loadConfiguration(new java.io.StringReader(shipped("menus/zh/example.yml")));

            assertThat(zh.getInt("size")).isEqualTo(en.getInt("size"));
            assertThat(zh.getString("bind-item")).isEqualTo(en.getString("bind-item"));
            assertThat(zh.getConfigurationSection("buttons").getKeys(false))
                    .containsExactlyElementsOf(en.getConfigurationSection("buttons").getKeys(false));
            for (String button : en.getConfigurationSection("buttons").getKeys(false)) {
                String path = "buttons." + button + ".";
                for (String key : new String[] {"item", "position", "price", "close-on-click", "open-menu"}) {
                    assertThat(zh.get(path + key)).as(path + key).isEqualTo(en.get(path + key));
                }
                assertThat(zh.getStringList(path + "player-commands")).isEqualTo(en.getStringList(path + "player-commands"));
                if (button.equals("rules")) {
                    // The rules are text sent to the player, so they differ by language.
                    assertThat(zh.getStringList(path + "console-commands"))
                            .hasSameSizeAs(en.getStringList(path + "console-commands"))
                            .allMatch(command -> command.startsWith("minecraft:tell {player} "));
                } else {
                    assertThat(zh.getStringList(path + "console-commands"))
                            .isEqualTo(en.getStringList(path + "console-commands"));
                }
            }
        }
    }
}
