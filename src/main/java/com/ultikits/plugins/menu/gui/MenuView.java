package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.gui.ModernMenu.Action;
import com.ultikits.plugins.menu.gui.ModernMenu.Page;
import com.ultikits.plugins.menu.model.ButtonDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.layout.*;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import static com.ultikits.plugins.menu.gui.MenuArt.*;

/** Expand placeholders and snapshot previews in UiPage.view on the viewer thread, never while measuring. */
final class MenuView implements UiComponent<Action> {
    record Card(ButtonDefinition button, Text name, Text lore, Text reason, Text hint, Action action, boolean offline,
                int hintBytes) {
        boolean paid() { return button.getPrice() > 0; }
        boolean link() { return present(button.getOpenMenu()); }
        String amount() { return price(button); }

        // Estimate the target, tooltip and badges in equivalent drawing layers for pagination.
        int layerCost() {
            return MenuArt.iconLayers(button.getItem()) + 4 + hintBytes / 32
                    + (button.getCustomModelData() > 0 ? 10 : 0) + (paid() ? 12 : 0) + (link() ? 7 : 0);
        }
    }

    final Page page;
    final Text title, subtitle, info, feedback, back, previous, next, more, total, enter, select, empty, later;
    final List<Card> cards;
    final List<Text> paragraphs;
    final Map<String, Text> headings = new LinkedHashMap<>();
    final Palette theme;
    final boolean error;

    MenuView(Messages messages, Player player, MenuService menus, Page page) {
        this.page = page;
        var menu = page.menu();
        theme = palette(menu.getTheme());
        UnaryOperator<String> display = value -> MenuActions.parsePlaceholders(player, value).replace('\u00a7', '&');
        Function<String, Text> expand = value -> Text.literal(LegacyConfigText.text(display.apply(value)));
        title = menu.displayTitle(messages, display);
        subtitle = expand.apply(menu.getSubtitle());
        paragraphs = display.apply(menu.getText()).stripTrailing().lines()
                .map(line -> Text.literal(LegacyConfigText.text(line))).toList();
        menu.getSections().forEach((id, value) -> headings.put(id, expand.apply(value)));
        back = Text.of(messages.key("menu.panel.back"));
        previous = Text.of(messages.key("menu.panel.previous"));
        next = Text.of(messages.key("menu.panel.next"));
        more = Text.of(messages.key("menu.panel.more"));
        enter = Text.of(messages.key("menu.panel.enter"));
        select = Text.of(messages.key("menu.panel.select"));
        empty = Text.of(messages.key("menu.panel.empty"));
        later = Text.of(messages.key("menu.panel.later"));
        total = Text.of(messages.key("menu.panel.total"), Arg.number("count", menu.getButtons().size()));
        boolean unavailable = menu.getButtons().values().stream().anyMatch(b -> b.getPrice() > 0) && !EconomyUtils.isAvailable();
        Text offline = Text.of(messages.key("menu.panel.offline"));
        boolean balance = menu.getInfo().contains("%vault_eco_balance");
        info = unavailable && balance ? offline : expand.apply(menu.getInfo());
        feedback = page.feedback() != null ? page.feedback() : unavailable && !balance ? offline : null;
        error = page.error() || unavailable && page.feedback() == null;
        cards = menu.getButtons().values().stream().map(b -> {
            var target = present(b.getOpenMenu()) ? menus.getMenu(b.getOpenMenu()) : null;
            Text reason = null;
            if (denied(player, b.getPermission())) reason = Text.of(messages.key("menu.panel.locked"));
            else if (present(b.getOpenMenu()) && (target == null || denied(player, MenuAccess.BASE_PERMISSION)
                    || denied(player, target.getPermission()))) reason = Text.of(messages.key("menu.panel.missing"));
            else if (b.getPrice() > 0) {
                if (unavailable) reason = offline;
                else if (!EconomyUtils.has(player, b.getPrice())) reason = Text.of(messages.key("menu.panel.poor"));
            }
            var item = Component.translatable(b.getItem().translationKey());
            String material = b.getItem().name().toLowerCase(Locale.ROOT).replace('_', ' ');
            String readable = Character.toUpperCase(material.charAt(0)) + material.substring(1);
            Text name = present(b.getName()) ? expand.apply(b.getName()) : Text.plain(readable);
            var full = messages.render(name, player);
            var hint = Component.text().append(full).appendNewline().append(item);
            var lore = b.getLore().stream().map(expand).toList();
            List<Text> details = new ArrayList<>(lore);
            if (b.getPrice() > 0) details.add(Text.of(messages.key("menu.panel.price"), Arg.string("price", price(b))));
            if (reason != null) details.add(reason);
            if (present(b.getOpenMenu())) details.add(Text.of(messages.key("menu.panel.link"), Arg.string("menu", b.getOpenMenu())));
            if (b.getCustomModelData() > 0) details.add(Text.of(messages.key("menu.panel.model"),
                    Arg.string("model", Integer.toString(b.getCustomModelData()))));
            details.forEach(text -> hint.appendNewline().append(messages.render(text, player)));
            Component tooltip = hint.build();
            return new Card(b, name, lore.isEmpty() ? null : lore.getFirst(), reason, Text.literal(tooltip),
                    new Action(b.getId(), page.index(), LegacyConfigText.plain(full)), reason == offline,
                    LegacyConfigText.plain(tooltip).getBytes(StandardCharsets.UTF_8).length);
        }).toList();
    }

    private static boolean denied(Player player, String permission) {
        return present(permission) && !player.hasPermission(permission);
    }

    private static boolean present(String s) { return s != null && !s.isEmpty(); }

    static String price(ButtonDefinition button) {
        var amount = BigDecimal.valueOf(button.getPrice()).stripTrailingZeros();
        return amount.toPlainString().length() <= 20 ? amount.toPlainString() : amount.toString();
    }

    Layout<Action> layout() {
        return Layout.<Action>builder(MenuPages.panel(title)).theme(Theme.DARK).noTitle()
                .style(LayoutPart.PLATE, (style, state) -> style.fill(INK).border(0x57647d))
                .style(LayoutPart.LEAVE, (style, state) -> style.fill(CARD).textColor(MUTED)
                        .border(SLOT).borderWidth(1).radius(0).bold(false))
                .root(this).build();
    }

    @Override public Node<Action> build(BuildScope scope) {
        return new MenuPanel(scope, this, new MenuPages(scope, this)).draw();
    }

    @Override public Node<Action> buildPlain(BuildScope scope) {
        var pages = new MenuPages(scope, this);
        List<Node<Action>> nodes = new ArrayList<>();
        for (Text label : List.of(title, subtitle, info)) {
            if (!scope.plain(label).isBlank()) nodes.add(Node.text(label));
        }
        if (feedback != null) nodes.add(Node.text(feedback));
        if (page.parent() != null) nodes.add(Node.target(back, Action.page(-1), Node.text(back)));
        if (pages.rows.isEmpty() && pages.lines.isEmpty()) {
            nodes.add(Node.text(empty));
            nodes.add(Node.text(later));
        }
        for (var line : pages.lines) nodes.add(Node.text(line.text()));
        for (var row : pages.rows) {
            if (row.heading() != null) nodes.add(Node.text(row.heading()));
            for (Card c : row.cards()) {
                nodes.add(Node.text(c.hint));
                Text label = c.paid() ? Text.plain(c.amount() + " · " + c.action.name()) : c.name;
                nodes.add(Node.target(label, c.action, Node.text(label)).hint(c.hint));
            }
        }
        if (pages.count > 1) nodes.add(Node.text(pages.counter()));
        if (pages.index > 0) nodes.add(Node.target(previous, Action.page(pages.index - 1), Node.text(previous)));
        if (pages.index + 1 < pages.count) nodes.add(Node.target(next, Action.page(pages.index + 1), Node.text(next)));
        return Node.column(1, nodes);
    }
}
