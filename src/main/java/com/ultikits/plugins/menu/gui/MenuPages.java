package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.gui.MenuView.Card;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.layout.BuildScope;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;

import java.text.BreakIterator;
import java.util.*;

import static com.ultikits.ultitools.ui.layout.FontSize.*;

/** Pack whole rows, counting a repeated section heading against every page it appears on. */
final class MenuPages {
    record Row(Text heading, List<Card> cards, int pitch, boolean hero) {}
    record Line(Text text, boolean heading) {}
    final List<Row> rows = new ArrayList<>();
    final List<Line> lines = new ArrayList<>();
    final BuildScope scope;
    final MenuView view;
    int count = 1, index, height;
    boolean footer;

    MenuPages(BuildScope scope, MenuView view) {
        this.scope = scope;
        this.view = view;
        footer = view.page.parent() != null;
        if (!view.paragraphs.isEmpty()) paper();
        else if (view.cards.isEmpty()) height = footer ? 135 : 108;
        else buttons();
    }

    // Resolving even a tooltip with italic, underline or strikethrough forces plain fallback.
    // Keep colors, bold, translation keys and line breaks. Plain dialogs use the untouched originals.
    Text display(Text text) {
        return scope.singleLine(panel(text));
    }

    static Text panel(Text text) {
        return text instanceof Text.Literal l ? Text.literal(measurable(l.component())) : text;
    }

    private static Component measurable(Component component) {
        component = component.style(Style.style().color(component.color())
                .decoration(TextDecoration.BOLD, component.decoration(TextDecoration.BOLD)).build());
        return component.children(component.children().stream().map(MenuPages::measurable).toList());
    }

    Text counter() { return Text.plain((index + 1) + " / " + count); }

    private boolean mini(Card card) {
        return !card.paid() && !card.link() && card.lore() == null && !card.button().isFeatured()
                && (card.button().getPermission() == null || card.button().getPermission().isEmpty())
                && scope.width(display(card.name()), MEDIUM, true) <= 86;
    }

    int reserve(Card card) {
        return (card.link() ? 8 : 0) + (card.paid() ? Math.max(33, 13 + scope.width(Text.plain(card.amount()), BODY, true)) : 0);
    }

    private boolean full(Card card) {
        return card.button().isFeatured() || reserve(card) > 70
                || card.paid() && scope.width(display(card.name()), SMALL, true) > 105 - reserve(card);
    }

    private void buttons() {
        boolean grouped = view.cards.stream().anyMatch(card -> !card.button().getSection().isEmpty());
        int budget = footer ? 108 : 126;
        var all = new ArrayList<Row>();
        if (!grouped && view.cards.size() == 3 && view.cards.stream().allMatch(this::mini)) {
            all.add(new Row(null, view.cards, 72, false));
        } else {
            boolean roomy = !grouped && view.cards.size() <= 6;
            for (int i = 0; i < view.cards.size();) {
                var card = view.cards.get(i++);
                int from = i - 1;
                if (!full(card) && i < view.cards.size()) {
                    var next = view.cards.get(i);
                    if (next.button().getSection().equals(card.button().getSection()) && !full(next)) i++;
                }
                boolean hero = card.button().isFeatured() && (!card.paid()
                        || reserve(card) <= 49 && scope.width(display(card.name()), SMALL, true) <= 173);
                all.add(new Row(null, view.cards.subList(from, i), hero || roomy ? 36 : 27, hero));
            }
            if (roomy && all.size() * 36 > budget)
                all.replaceAll(row -> row.hero ? row : new Row(null, row.cards, 27, false));
        }
        var pages = pack(all, budget);
        if (pages.size() > 1 && budget > 108) pages = pack(all, 108);
        count = pages.size();
        index = Math.min(view.page.index(), count - 1);
        rows.addAll(pages.get(index));
        int used = rows.stream().mapToInt(r -> r.pitch + (r.heading == null ? 0 : 18)).sum();
        footer |= count > 1 || view.feedback != null && used <= 108;
        height = Math.clamp(36 + used + (footer ? 27 : 0), 90, 162);
    }

    private List<List<Row>> pack(List<Row> all, int budget) {
        var pages = new ArrayList<List<Row>>();
        pages.add(new ArrayList<>());
        int used = 0, buttons = 0, layers = 0;
        String last = null;
        for (Row row : all) {
            String group = row.cards.getFirst().button().getSection();
            Text title = view.headings.get(group);
            if (title != null && scope.plain(display(title)).isBlank()) title = null;
            boolean first = !group.equals(last);
            // Hand-drawn item substitutes can take tens of rectangles each. Leave room for the header,
            // status badges and full tooltips, even when every slot would fit geometrically.
            int cost = row.cards.stream().mapToInt(Card::layerCost).sum();
            if ((used > 0 && layers + cost > 220) || used + row.pitch + (first && title != null ? 18 : 0) > budget
                    || buttons + row.cards.size() > 8) {
                pages.add(new ArrayList<>());
                used = buttons = layers = 0;
                first = true;
            }
            layers += cost;
            last = group;
            pages.getLast().add(new Row(first ? title : null, row.cards, row.pitch, row.hero));
            used += row.pitch + (first && title != null ? 18 : 0);
            buttons += row.cards.size();
        }
        return pages;
    }

    private void paper() {
        List<Line> all = new ArrayList<>();
        for (int i = 0; i < view.paragraphs.size(); i++) {
            Text text = view.paragraphs.get(i);
            boolean heading = (i == 0 || scope.plain(panel(view.paragraphs.get(i - 1))).isBlank())
                    && i + 1 < view.paragraphs.size() && !scope.plain(panel(view.paragraphs.get(i + 1))).isBlank()
                    && scope.width(display(text), BODY, true) <= 120;
            if (scope.width(display(text), BODY, heading) <= 245) all.add(new Line(text, heading));
            else wrap(text, 245).forEach(part -> all.add(new Line(part, false)));
        }
        List<List<Line>> pages = new ArrayList<>();
        for (int i = 0; i < all.size();) {
            if (scope.plain(panel(all.get(i).text)).isBlank()) { i++; continue; }
            int end = Math.min(all.size(), i + 9);
            if (end < all.size() && all.get(end - 1).heading) end--;
            int stop = end;
            while (stop > i && scope.plain(panel(all.get(stop - 1).text)).isBlank()) stop--;
            pages.add(all.subList(i, stop));
            i = end;
        }
        if (pages.isEmpty()) pages.add(List.of());
        count = pages.size();
        index = Math.min(view.page.index(), count - 1);
        lines.addAll(pages.get(index));
        footer |= count > 1 || view.feedback != null;
        height = Math.clamp(57 + lines.size() * 9 + (footer ? 24 : 0), 108, 162);
    }

    List<Text> wrap(Text text, int width) {
        String plain = scope.plain(panel(text));
        var all = new ArrayList<Text>();
        var words = BreakIterator.getLineInstance(scope.locale());
        var chars = BreakIterator.getCharacterInstance(scope.locale());
        words.setText(plain);
        chars.setText(plain);
        Component source = text instanceof Text.Literal l ? l.component() : scope.resolve().apply(text);
        int start = 0;
        while (start < plain.length()) {
            int end = start, word = start;
            for (int at = chars.following(start); at != BreakIterator.DONE; at = chars.next()) {
                Text part = Text.literal(slice(source, start, at, new int[1]));
                if (scope.width(display(part), BODY, false) > width && end > start) break;
                end = at;
                if (words.isBoundary(at)) word = at;
            }
            if (end < plain.length() && word > start) end = word;
            all.add(Text.literal(slice(source, start, end, new int[1])));
            start = end;
        }
        return all;
    }

    // Paragraphs consist of literal legacy text. Preserve inherited colors and weight across wraps.
    private Component slice(Component node, int from, int to, int[] offset) {
        String value = node instanceof TextComponent literal ? literal.content() : "";
        int begin = Math.clamp(from - offset[0], 0, value.length());
        int end = Math.clamp(to - offset[0], 0, value.length());
        var part = Component.text(value.substring(begin, end)).style(node.style());
        offset[0] += value.length();
        for (Component child : node.children()) {
            if (offset[0] >= to) break;
            Component run = slice(child, from, to, offset);
            if (offset[0] > from) part = part.append(run);
        }
        return part;
    }
}
