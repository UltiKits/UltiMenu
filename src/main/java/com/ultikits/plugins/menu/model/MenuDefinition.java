package com.ultikits.plugins.menu.model;

import com.ultikits.plugins.menu.text.LegacyConfigText;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import lombok.Data;
import org.bukkit.Material;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

@Data
public class MenuDefinition {
    private String fileName;
    private boolean modern;
    private String subtitle = "";
    private String info = "";
    private String scene = "lift";
    private String theme = "snow";
    private String text = "";
    private Map<String, String> sections = new LinkedHashMap<>();
    private int size = 27;
    /** The title the menu file sets, or {@code null} when it sets none (see {@link #displayTitle}). */
    private String title = null;
    private String permission = null;
    /** Explicit opt-in command label; unrelated to the removed legacy {@code command} key. */
    private String openCommand = null;
    private Material bindItem = null;
    private String bindName = null;
    private String bindLore = null;
    private Map<String, ButtonDefinition> buttons = new LinkedHashMap<>();

    /**
     * The title to show: the menu file's own, or, when it sets none, the language file's default
     * title in the language in force now. Resolved each time it is shown rather than when the file is
     * read, because {@code /ul reload} can switch the language without re-reading menu files.
     *
     * @param messages the module catalogue that supplies the default title
     * @param substitute the placeholder expansion for a configured title
     * @return the title to render for the recipient
     */
    public Text displayTitle(Messages messages, UnaryOperator<String> substitute) {
        return title == null ? Text.of(messages.key("menu.gui.default_title"))
                : Text.literal(LegacyConfigText.text(substitute.apply(title)));
    }
}
