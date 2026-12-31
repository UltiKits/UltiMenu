package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.gui.ModernMenu.Action;
import com.ultikits.ultitools.ui.UiIcon;
import com.ultikits.ultitools.ui.layout.*;
import org.bukkit.Material;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class MenuArt {
    static final int INK = 0x151929, CARD = 0x252c41, SLOT = 0x0d1120, WHITE = 0xfff9ee,
            MUTED = 0xc0c9df, GOLD = 0xffdb87, RED = 0xffa39b, GREEN = 0x91edb4, PAPER = 0xffefcf;
    record Palette(int accent, int sky, int far, int ridge, int light) {}
    private static final List<Palette> COLORS = List.of(
            new Palette(0xa4e3ff, 0x203650, 0x35587c, 0x6377a6, 0xffba87),
            new Palette(0xffd18a, 0x442c42, 0x794059, 0xbf5a65, 0xffab69),
            new Palette(0xffc1d1, 0x442f51, 0x744273, 0xbc6284, 0xffc286),
            new Palette(0x93e6c8, 0x193743, 0x285566, 0x488782, 0xffd489));
    private static final Set<String> ICONS = new HashSet<>();
    private static final Map<String, Node<Action>> ART = new HashMap<>();

    static {
        try (var names = read("menu-icons.txt"); var art = read("menu-art.txt")) {
            names.lines().skip(1).forEach(line -> Collections.addAll(ICONS, line.split(" +")));
            var entries = art.lines().toList();
            for (int i = 0; i < entries.size();) {
                String[] header = entries.get(i++).split(" ");
                int first = i;
                while (i < entries.size() && Character.isDigit(entries.get(i).charAt(0))) i++;
                var layers = entries.subList(first, i);
                int width = Integer.parseInt(header[1]), height = Integer.parseInt(header[2]);
                if (width == 96) {
                    for (var theme : COLORS) ART.put(header[0] + theme.sky, draw(layers, width, height, theme));
                } else ART.put(header[0], draw(layers, width, height, COLORS.getFirst()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BufferedReader read(String file) {
        return new BufferedReader(new InputStreamReader(MenuArt.class.getResourceAsStream("/" + file), StandardCharsets.UTF_8));
    }

    // Each resource layer is x, y, width, height, color. Paint large areas first, then details.
    record Patch(int width, int height, int rgb) implements UiComponent<Action> {
        @Override public Node<Action> build(BuildScope scope) {
            return Node.box(Style.builder().width(width).height(height).fill(rgb).build(), Node.space(1, 1));
        }
    }

    private static Node<Action> draw(List<String> layers, int width, int height, Palette theme) {
        var canvas = Canvas.<Action>builder(width, height);
        for (String layer : layers) {
            String[] fields = layer.split(" ");
            int rgb = switch (fields[4]) {
                case "F" -> theme.far;
                case "R" -> theme.ridge;
                case "L" -> theme.light;
                case "A" -> theme.accent;
                default -> Integer.decode(fields[4]);
            };
            canvas.at(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]),
                    new Patch(Integer.parseInt(fields[2]), Integer.parseInt(fields[3]), rgb));
        }
        return canvas.build();
    }

    static Node<Action> scene(String name, Palette theme) { return ART.get(name + theme.sky); }

    static int iconLayers(Material item) {
        String key = item.name().toLowerCase(Locale.ROOT);
        if (ICONS.contains(key)) return 1;
        return ART.get(key) instanceof Node.Stack<?> stack ? stack.layers().size() : 4;
    }

    static Node<Action> icon(Material item) {
        String key = item.name().toLowerCase(Locale.ROOT);
        if (ICONS.contains(key)) return Node.icon(UiIcon.item(item), 16);
        if (ART.containsKey(key)) return ART.get(key);
        return Canvas.<Action>builder(16, 16)
                .at(2, 1, Shape.rectangle().width(12).height(14).fill(GOLD).build())
                .at(10, 1, Shape.rectangle().width(4).height(4).fill(0xd1843d).build())
                .at(4, 4, Shape.rectangle().width(3).height(3).fill(INK).build())
                .at(5, 10, Shape.rectangle().width(6).height(1).fill(INK).build()).build();
    }

    static Palette palette(String name) {
        if (!name.startsWith("#")) return COLORS.get(List.of("snow", "apricot", "blossom", "mint").indexOf(name));
        int color = Integer.decode(name);
        var base = COLORS.stream().min(Comparator.comparingInt(p -> distance(p.accent, color))).orElseThrow();
        return new Palette(contrast(color, base.sky, INK, CARD), base.sky, base.far, base.ridge, base.light);
    }

    private static int distance(int a, int b) {
        int sum = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int diff = (a >> shift & 255) - (b >> shift & 255);
            sum += diff * diff;
        }
        return sum;
    }

    static int contrast(int color, int... backgrounds) {
        int toward = backgrounds[0] == PAPER ? 0 : 255;
        for (int amount = 0; amount <= 100; amount++) {
            int mixed = 0;
            for (int shift = 0; shift <= 16; shift += 8) {
                int channel = color >> shift & 255;
                mixed |= ((channel * (100 - amount) + toward * amount + 50) / 100) << shift;
            }
            double fg = luminance(mixed) + .05;
            if (Arrays.stream(backgrounds).allMatch(bg -> {
                double ratio = fg / (luminance(bg) + .05);
                return ratio >= 4.5 || ratio <= 1 / 4.5;
            })) return mixed;
        }
        return WHITE;
    }

    private static double luminance(int color) {
        return .2126 * linear(color >> 16) + .7152 * linear(color >> 8) + .0722 * linear(color);
    }

    private static double linear(int channel) {
        double value = (channel & 255) / 255.0;
        return value <= .04045 ? value / 12.92 : Math.pow((value + .055) / 1.055, 2.4);
    }
}
