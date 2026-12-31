package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.gui.MenuView.Card;
import com.ultikits.plugins.menu.gui.ModernMenu.Action;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.layout.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;

import java.text.BreakIterator;

import static com.ultikits.plugins.menu.gui.MenuArt.*;
import static com.ultikits.plugins.menu.gui.MenuPages.panel;
import static com.ultikits.ultitools.ui.layout.FontSize.*;

final class MenuPanel {
    private final BuildScope scope;
    private final MenuView view;
    private final MenuPages pages;
    private final int accent;
    private final boolean banner;
    private Canvas.Builder<Action> canvas;

    MenuPanel(BuildScope scope, MenuView view, MenuPages pages) {
        this.scope = scope;
        this.view = view;
        this.pages = pages;
        accent = view.theme.accent();
        int available = (pages.count > 1 ? 179 : 286) - (view.page.parent() == null ? 2 : 81) - 12;
        banner = view.feedback != null && (!pages.footer
                || scope.width(Text.plain(scope.plain(pages.display(view.feedback))), BODY, false) > available);
        canvas = Canvas.builder(288, pages.height);
    }

    Node<Action> draw() {
        header();
        int y = 36;
        if (!pages.lines.isEmpty()) paper();
        else if (pages.rows.isEmpty()) empty();
        for (var row : pages.rows) {
            if (row.heading() != null) {
                rect(1, y + 1, 5, 6, accent);
                rect(3, y + 6, 1, 1, INK);
                int start = 18 + label(11, y, row.heading(), BODY, 261, accent, INK, true, true);
                rect(start, y + 4, 288 - start, 1, 0x45516a);
                y += 18;
            }
            int width = switch (row.cards().size()) { case 1 -> 288; case 2 -> 142; default -> 92; };
            int x = 0;
            for (Card card : row.cards()) {
                var root = canvas;
                int height = row.pitch() == 72 ? 63 : row.pitch() - 3;
                canvas = Canvas.builder(width, height);
                if (row.hero()) ticket(card);
                else if (height == 63) mini(card);
                else normal(card, width, height);
                // No persistent key: an old click must never carry across a redraw.
                root.at(x, y - 3, Node.target(pages.display(card.name()), card.action(), canvas.build())
                        .hint(panel(card.hint())));
                canvas = root;
                x += width == 92 ? 98 : 146;
            }
            y += row.pitch();
        }
        if (pages.footer) footer();
        return canvas.build();
    }

    private void rect(int x, int y, int w, int h, int color) {
        canvas.at(x, y, new Patch(w, h, color));
    }

    private void tile(int x, int y, int w, int h, int color) {
        canvas.at(x, y, Shape.rectangle().width(w).height(h).radius(2).fill(color).build());
    }

    private void mark(int x, int y, int color, String... rows) {
        for (int i = 0; i < rows.length; i++) {
            String row = rows[i];
            for (int start = row.indexOf('1'); start >= 0;) {
                int end = row.indexOf('0', start);
                if (end < 0) end = row.length();
                rect(x + start, y + i, end - start, 1, color);
                start = row.indexOf('1', end);
            }
        }
    }

    private void arrow(int x, int y, int color, boolean right) {
        if (right) mark(x, y, color, "100", "110", "011", "110", "100");
        else mark(x, y, color, "001", "011", "110", "011", "001");
    }

    private void lock(int x, int y) {
        mark(x, y, RED, "01110", "10001", "10001", "11111", "11011", "11111");
    }

    private Component readable(Component component, int bg) {
        if (component.color() != null) component = component.color(TextColor.color(contrast(component.color().value(), bg)));
        return component.children(component.children().stream().map(child -> readable(child, bg)).toList());
    }

    // Keep legacy colors only where they contrast with the actual surface.
    private int label(int x, int y, Text original, FontSize size, int limit, int color, int bg, boolean bold, boolean hint) {
        Text text = Text.literal(readable(scope.resolve().apply(pages.display(original)), bg));
        while (size != SMALL && scope.width(text, size, bold) > limit) size = FontSize.values()[size.ordinal() - 1];
        boolean shortened = scope.width(text, size, bold) > limit;
        if (shortened) {
            var chars = BreakIterator.getCharacterInstance(scope.locale());
            chars.setText(scope.plain(text));
            int end = 0;
            for (int i = chars.next(); i != BreakIterator.DONE; i = chars.next()) {
                if (scope.width(scope.prefix(text, i), size, bold) + scope.width(Text.plain("..."), size, bold) > limit) break;
                end = i;
            }
            text = Text.literal(Component.empty().append(scope.resolve().apply(scope.prefix(text, end))).append(Component.text("...")));
        }
        Node<Action> line = Node.<Action>text(text).size(size).color(color).bold(bold);
        canvas.at(x, y, shortened && hint ? Node.hover(text, panel(original), line) : line);
        return scope.width(text, size, bold);
    }

    private void center(int mid, int y, Text text, FontSize size, int width, int color, int bg) {
        int len = scope.width(pages.display(text), size, true);
        label(mid - Math.min(len, width) / 2, y, text, size, width, color, bg, true, false);
    }

    private void header() {
        int sky = view.theme.sky();
        tile(0, 2, 288, 27, sky);
        if (banner) {
            // A result replaces the scenery when it would be clipped by the navigation controls.
            var lines = pages.wrap(Text.plain(scope.plain(pages.display(view.feedback))), 245);
            int start = view.page.offset() < lines.size() ? view.page.offset() : 0;
            int color = view.error ? RED : GREEN;
            if (view.error) lock(6, 11);
            else mark(6, 11, GREEN, "0000011", "0000110", "1001100", "1111000", "0110000");
            for (int i = start; i < Math.min(start + 2, lines.size()); i++)
                label(18, 9 + (i - start) * 9, lines.get(i), BODY, 245, color, sky, false, false);
            if (lines.size() > 2) {
                int next = start + 2 < lines.size() ? start + 2 : 0;
                canvas.at(266, 3, Node.target(view.more, Action.page(-2 - next), Node.space(21, 22)));
                arrow(275, 12, accent, true);
            }
            rect(1, 28, 286, 1, color);
            return;
        }
        Text info = view.info;
        int right = scope.width(pages.display(info), BODY, false);
        boolean sub = !scope.plain(pages.display(view.subtitle)).isBlank();
        FontSize size = sub ? MEDIUM : TITLE;
        int left = Math.max(scope.width(pages.display(view.title), size, true), scope.width(pages.display(view.subtitle), SMALL, false));
        int shift = left > 84 && right <= 59 ? 12 : 0;
        int room = right == 0 ? 154 : 84 + shift;
        var art = scene(view.page.menu().getScene(), view.theme);
        if (art != null && left <= room && right <= 71 - shift) {
            canvas.at(right == 0 ? 184 : 112 + shift, 2, art);
        } else {
            right = Math.min(right, 104);
            room = 249 - right;
        }
        rect(1, 28, 286, 1, accent);
        rect(1, 27, 38, 1, accent);
        canvas.at(5, 7, icon(Material.LANTERN));
        label(26, 9, view.title, size, room, WHITE, sky, true, true);
        if (sub) label(26, 18, view.subtitle, SMALL, room, MUTED, sky, false, true);
        if (right > 0) label(281 - right, 9, info, BODY, right, accent, sky, false, true);
    }

    private void sprite(Card card, int x, int y) {
        canvas.at(x, y, icon(card.button().getItem()));
        if (card.button().getCustomModelData() > 0) {
            tile(x + 10, y + 10, 8, 8, SLOT);
            mark(x + 12, y + 11, GOLD, "00100", "01110", "11111", "01110", "00100");
        }
    }

    private void mini(Card card) {
        tile(0, 0, 92, 63, CARD);
        rect(3, 61, 86, 1, view.theme.far());
        tile(30, 7, 32, 30, view.theme.sky());
        rect(34, 36, 24, 1, accent);
        sprite(card, 38, 13);
        mark(20, 14, accent, "00100", "00100", "11111", "00100", "00100");
        rect(67, 27, 2, 2, GOLD);
        center(46, 48, card.name(), MEDIUM, 86, WHITE, CARD);
    }

    private void normal(Card card, int width, int height) {
        boolean locked = card.reason() != null, room = height == 33;
        int bg = locked ? 0x302c40 : CARD;
        tile(0, 0, width, height, bg);
        int slot = room ? 5 : 1;
        tile(4, slot, 22, 22, SLOT);
        sprite(card, 7, slot + 3);
        label(31, card.lore() == null && !locked ? 12 : 3, card.name(), MEDIUM, width - 37 - pages.reserve(card),
                locked ? MUTED : WHITE, bg, true, false);
        if (card.link()) arrow(width - 10, 5, accent, true);
        if (card.paid()) {
            Text price = Text.plain(card.amount());
            int edge = width - 6 - (card.link() ? 8 : 0);
            int x = Math.max(44, edge - scope.width(price, BODY, true));
            label(x, 3, price, BODY, edge - x, GOLD, bg, true, false);
            tile(x - 10, 4, 6, 7, 0xd1843d);
            rect(x - 9, 4, 4, 5, 0xffdf75);
            rect(x - 8, 5, 1, 3, 0xfff8bd);
        }
        if (card.lore() != null && (!locked || room || card.offline())) {
            int left = card.offline() ? 40 : 31;
            label(left, room && (!locked || card.offline()) ? 21 : 12, card.lore(), SMALL, width - left - 6, MUTED, bg, false, false);
        }
        if (locked) {
            int y = room ? 21 : 12;
            lock(31, y + 1);
            if (!card.offline()) label(40, y, card.reason(), SMALL, width - 46, RED, bg, false, false);
        }
    }

    private void ticket(Card card) {
        boolean locked = card.reason() != null;
        int bg = locked ? 0x3a3141 : view.theme.sky(), edge = locked ? 0xafbcd4 : accent;
        tile(0, 0, 288, 33, bg);
        rect(2, 0, 284, 1, edge);
        rect(0, 2, 3, 29, edge);
        tile(8, 4, 25, 25, SLOT);
        sprite(card, 13, 9);
        for (int k = 4; k < 31; k += 5) rect(222, k, 1, 2, edge);
        for (int j = 0; j < 3; j++) {
            rect(219 + j, j, 7 - 2 * j, 1, INK);
            rect(219 + j, 32 - j, 7 - 2 * j, 1, INK);
        }
        int stub = locked ? 0x512f43 : accent;
        tile(230, 5, 52, 23, stub);
        Text status = card.paid() ? Text.plain(card.amount()) : locked ? card.reason() : card.link() ? view.enter : view.select;
        if (locked) lock(233, 13);
        else arrow(272, 14, INK, true);
        center(locked ? 260 : 253, 12, status, card.paid() ? BODY : MEDIUM, 41, locked ? RED : INK, stub);
        Text detail = locked && card.paid() && !card.offline() ? card.reason() : card.lore();
        label(40, detail == null ? 12 : 3, card.name(), TITLE, 173, locked ? MUTED : WHITE, bg, true, false);
        if (detail != null) label(40, 21, detail, BODY, 173, locked ? RED : accent, bg, false, false);
    }

    private void paper() {
        int h = 24 + 9 * pages.lines.size();
        tile(0, 33, 288, h, 0xd59c68);
        tile(0, 33, 288, h - 2, PAPER);
        rect(8, 33, 1, h - 2, 0xdbb58c);
        rect(10, 33, 1, h - 2, 0xefcca5);
        rect(266, 33, 11, 21, 0xbc5650);
        for (int k = 0; k < 5; k++) rect(267 + k, 49 + k, 9 - 2 * k, 1, PAPER);
        int y = 45;
        for (var line : pages.lines) {
            if (!scope.plain(pages.display(line.text())).isBlank())
                label(19, y, line.text(), BODY, 245, line.heading() ? 0x81432a : 0x372937, PAPER, line.heading(), false);
            y += 9;
        }
    }

    private void empty() {
        tile(0, 33, 288, 66, CARD);
        rect(84, 62, 23, 18, 0x86504a);
        rect(87, 64, 17, 10, INK);
        rect(83, 74, 25, 3, 0xeb995b);
        for (int i = 0; i < 5; i++) {
            int color = i % 2 == 1 ? WHITE : 0xec6650;
            rect(83 + i * 5, 54, 5, 7, color);
            tile(83 + i * 5, 60, 5, 4, color);
        }
        rect(82, 53, 27, 2, WHITE);
        rect(92, 66, 7, 5, GOLD);
        rect(94, 68, 3, 1, 0x7b443c);
        label(119, 54, view.empty, MEDIUM, 150, WHITE, CARD, true, false);
        label(119, 72, view.later, BODY, 158, MUTED, CARD, false, false);
    }

    private void footer() {
        int y = pages.height - 18;
        boolean back = view.page.parent() != null;
        if (back) control(0, 70, view.back, -1, true);
        if (pages.count > 1) {
            control(182, 27, view.previous, pages.index - 1, pages.index > 0);
            control(261, 27, view.next, pages.index + 1, pages.index + 1 < pages.count);
            center(235, y, pages.counter(), BODY, 49, WHITE, INK);
        }
        int x = back ? 81 : 2, edge = pages.count > 1 ? 179 : 286;
        if (view.feedback != null && !banner) {
            if (view.error) lock(x, y + 1);
            else mark(x, y + 1, GREEN, "0000011", "0000110", "1001100", "1111000", "0110000");
            label(x + 12, y, Text.plain(scope.plain(pages.display(view.feedback))), BODY, edge - x - 12, view.error ? RED : GREEN, INK, false, true);
        } else if (pages.count > 1 && !view.cards.isEmpty()) label(x, y, view.total, BODY, edge - x, MUTED, INK, false, true);
    }

    private void control(int x, int w, Text label, int index, boolean enabled) {
        var root = canvas;
        canvas = Canvas.builder(w, 16);
        tile(0, 0, w, 16, SLOT);
        tile(0, 0, w, 14, enabled ? 0x38435c : CARD);
        if (enabled) rect(2, 0, w - 4, 1, 0x57647d);
        arrow(w == 70 ? 10 : 12, 5, enabled ? accent : MUTED, x == 261);
        if (w == 70) center(36, 3, label, BODY, 42, WHITE, 0x38435c);
        Node<Action> control = canvas.build();
        if (enabled) control = Node.target(label, Action.page(index), control);
        root.at(x, pages.height - 21, control);
        canvas = root;
    }
}
