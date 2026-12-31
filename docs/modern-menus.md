# Modern menus

Save this as `quick.yml` directly in `plugins/UltiTools/pluginConfig/UltiTools-Menu/menus/`.
A new installation already includes this example in English or Chinese. An existing folder stays untouched.

```yaml
style: modern
title: Pocket guide
buttons:
  help: {item: BOOK, name: Help, player-commands: help}
  list: {item: PAPER, name: Online players, player-commands: list}
  menus: {item: MAP, name: More menus, player-commands: menu list}
```

Use two spaces per level. Keep a space after each colon. Quote text starting with
`&`, `#`, `%` or `{` and commands containing a colon followed by a space.
Run `/menu reload` as an administrator (`ultikits.menu.admin` and `ultikits.menu.use`), then
`/menu quick` as a player with `ultikits.menu.use`. The filename selects the menu.
Clicking Help runs `/help` with the player's own permissions. Reopen after any reload.

After a `style: modern` menu is first shown, players may see an optional resource pack
prompt on later joins. Players without the pack and older clients use plain dialogs
with the same information and actions. To disable the offer and keep dialogs plain,
set `dialog-panel.mode` to `"off"` in `plugins/UltiTools/config.yml` and run `/ul reload`.
This setting affects the entire framework.

首次显示 `style: modern` 菜单后，玩家以后进服时可能看到可选材质包提示。
没有材质包或使用旧客户端时，普通对话框保留相同内容和操作。
要关闭提示并统一使用普通对话框，在 `plugins/UltiTools/config.yml` 中将
`dialog-panel.mode` 设为 `"off"`，再执行 `/ul reload`。这项设置对整个框架生效。

## Group buttons and feature an action

Save the following as `town.yml`. Add `rules.yml` from the next example in the same folder.

```yaml
style: modern
title: Frostbridge
subtitle: "Welcome back, {player}"
info: "%server_online% online"
theme: snow
scene: lift
sections:
  guide:
    title: First visit
    buttons:
      rules:
        featured: true
        item: WRITABLE_BOOK
        name: Town rules
        lore: [Read before travelling]
        open-menu: rules
  common:
    title: Commands
    buttons:
      help: {item: BOOK, name: Help, player-commands: help}
```

Use unique IDs at each level. Start with a letter and use letters, digits, underscores and hyphens.
Avoid dots. Top-level buttons come first, followed by sections in file order. Cards fill rows
from left to right. Each page holds up to eight buttons. Detailed icons, long prices, headings and
featured rows may leave room for fewer. Empty sections take no space. A section heading repeats
when its buttons continue on a new page. A short list of three simple actions gets three columns.

Open `/menu town` and select Town rules. Back returns to the same page without repeating
the action. Directly opening `/menu rules` has no parent. Leave or Esc ends the session.

## Write a text page

Use `|` to preserve line breaks. Separate paragraphs with a blank line. Short first lines
above body text become headings. Long text wraps and paginates automatically.

```yaml
style: modern
title: Town rules
text: |
  Look after the farm
  Replant what you harvest.

  Find other players
  Use /list to see who is online.
```

## Menu keys

| Key | Default and behavior |
|---|---|
| `style` | Only `modern` selects a dialog. Omit it for a chest. Other nonempty values warn and use chest rules. |
| `title` | Localized Menu. A list or mapping warns and retains its text representation. |
| `subtitle`, `info` | Optional single lines under the title and at its right. Invalid values are ignored. Displayed balances never authorize purchases. |
| `theme` | `snow` (default), `apricot`, `blossom`, `mint` or a quoted RGB color such as `"#93E6C8"`. Dark accents are brightened for contrast. Invalid values use snow. |
| `scene` | `lift` (default), `harbor`, `grove` or `none`. Invalid values use lift. Long headings take priority over scenery. |
| `buttons` | Optional map of button IDs to definitions. A malformed group is skipped. |
| `sections` | Optional map. Each section takes an optional single-line `title` and a `buttons` map. Invalid titles, sections or button groups are skipped individually. |
| `text` | Optional text page. Valid buttons take precedence. Invalid or conflicting text is ignored. With neither, the menu shows an empty state. |
| `permission` | Optional extra permission on every entry route. A malformed value warns and is checked as converted text. |
| `open-command` | Optional shortcut such as `frosttown`. Start with an ASCII letter, at most 32 letters, digits, underscores or hyphens. No slash. Lowercased. Invalid, reserved (`menu`) and occupied labels are skipped. Duplicate claims disable both bindings. The removed `command` key has no effect. |
| `bind-item` | Optional held material for right-click, main hand first. Unknown materials, air and non-items disable the binding. Avoid identical bindings. |
| `bind-name`, `bind-lore` | Optional exact item name and substring of any one lore line, ignoring color. A malformed value warns and keeps the converted text for matching. |

## Button keys

| Key | Default and behavior |
|---|---|
| `item` | Required material name, case-insensitive. Missing, unknown, air and non-item materials skip the button. |
| `name` | Defaults to a readable material name. Malformed values warn and retain the converted text. Hover for full names and descriptions. |
| `featured` | Boolean, default false. A featured card takes its own row in place. Invalid values use an ordinary card. |
| `lore` | Optional list of lines. The card previews the first. A scalar is ignored and unreadable entries are skipped. |
| `player-commands`, `console-commands` | Optional single command or list, without leading slashes. Players run theirs first, then the console runs its commands. Invalid command structures skip the button. Use only trusted console commands and check recipients. |
| `price` | Unquoted number, default 0. Zero and negative are free. Quoted numbers, currency symbols, grouping separators and non-finite values skip the button. |
| `permission` | Optional button permission, checked again on click. Restricted buttons remain visible with a lock. |
| `open-menu` | Optional destination filename without `.yml`. A missing or forbidden destination leaves the menu open without charges or commands. As with permissions, malformed values warn and use converted text. |
| `close-on-click` | Boolean, default true. Invalid values use true. Set false to keep the page and see the result. A successful link opens its destination either way. |
| `custom-model-data` | Numeric, default 0. Non-numeric values use 0. A positive model ID is retained in the hint and marked on the base icon. Materials without a panel sprite use a substitute picture. |

Titles, headings, names, lore, text, subtitle and info accept `&` colors, `{player}` and
PlaceholderAPI tokens. Commands support the same variables. Install the matching expansions
for tokens such as `%server_online%` and `%vault_eco_balance%`, or omit them.
The menu reads colors returned by placeholders, including `§` codes. Panel text and
tooltips keep bold and colors, with contrast adjustments on the panel. Italic, underline
and strikethrough appear only in plain dialogs.

Each opening, page change or redraw refreshes the entire menu, including placeholders
on other pages and a balance check for each accessible paid option. Split large shops
into submenus if these lookups are slow. Cards with detailed hints or several badges
may use fewer than eight slots per page. Use fixed permission names, bindings and filenames.

### Run a command that opens a dialog

Keep `close-on-click: true` (the default) and omit `open-menu`. The menu closes before
running the command. With `close-on-click: false` or a submenu destination, a redraw
can cover a vanilla or third-party dialog opened directly by the command. A paid
command can still charge the player in that case.

## Charge for a button

**Clicking a paid button charges immediately.** A price alone costs money. The icon gives
no items by itself. Install Vault and an economy provider. Test with an ordinary player first.

```yaml
style: modern
title: Supplies
buttons:
  bread:
    item: BREAD
    name: Eight loaves
    price: 12
    console-commands: "minecraft:give {player} minecraft:bread 8"
    close-on-click: false
```

The menu checks access, the destination and every paid command name before charging.
Use the exact registered case. A missing command, unavailable economy, insufficient balance
or failed withdrawal prevents execution. Free buttons still work without Vault.
A registered command may have effects even when it refuses the sender or returns failure.
The charge stands in that case. A thrown exception stops the sequence and triggers one
refund attempt. If the player closes the menu, dies or disconnects after payment but
before the command task starts, the menu skips the command and requests a refund.
Online players receive a message with the refund outcome.
Earlier effects remain. If a refund fails or is uncertain, check the server log and
account history before adjusting the balance.

## Convert a chest

Back up the file outside `menus/`. Add `style: modern` and remove `size` and each
`position`, which modern menus ignore. Keep the items and commands. Reload and reopen.
To switch back, restore the original file and reload. Check warnings for misspelled keys,
especially prices, permissions and commands. Invalid settings warn and affect only the
indicated part. Invalid YAML can prevent the whole file from loading. Other files still load.
