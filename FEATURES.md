# UltiMenu — Feature Inventory

This document catalogues every operator- or player-visible function, command, content item and
configuration key in this repository, as read directly from source. It is an internal reference
for UAT execution and issue reconciliation — the public description of these features lives on
<https://doc.ultikits.com/>. Update this file in the same pull request as any feature change.

## Conventions

- **ID grammar:** `<repo-slug>.<area>.<action>`, dot-separated, every segment lowercase ASCII
  drawn from `[a-z0-9-]`. `<repo-slug>` is the repository name lowercased with no separators —
  `ultimenu` here, `ultichat`, `ultitools`, and `ultitools-example` for
  `UltiTools-External-Example`. `<area>` is the feature section's slug. `<action>` is the verb.
  A `config` row is the one shape that exceeds three segments and is exempt from the
  lowercase-ASCII rule for its key-path suffix:
  `<repo-slug>.config.<file-stem>.<yml key path>`, the key path keeping its own dots and its own
  casing verbatim from the yml file — a config ID is a citation of the key, not a re-derived
  slug. An ID changes only when the feature's identity changes, never on rewording. IDs are
  unique within a repository.
- **Menu-definition config rows use a format name, not a file name, as `<file-stem>` (repository
  extension of the grammar above).** This module's real configuration surface is not one bound
  file but a *format* — every `.yml` file a server owner drops into
  `plugins/UltiTools/pluginConfig/UltiTools-Menu/menus/` is independently parsed against the same schema (`MenuServiceImpl#parseMenuFile` /
  `#parseButton`), and the operator chooses the file's name freely (`menus/example.yml`,
  `menus/rules.yml`, …). Citing any one file's name as `<file-stem>` would be arbitrary and would
  not describe the other files that use the identical schema. These 29 rows therefore use the
  literal stand-in `menu-definition` — `ultimenu.config.menu-definition.size`,
  `ultimenu.config.menu-definition.buttons.item`, etc. — naming the schema the parser understands,
  not any single instance of it. This is the one config sub-shape in this document that is not
  bound by `@ConfigEntity`/`@ConfigEntry` at all; see the reconciliation table's own `@ConfigEntry`
  line for why the annotation-site count cannot see this surface.
- **Kind**, exactly these eight values: `command`, `config`, `event`, `gui`, `scheduled`,
  `placeholder`, `persistence`, `gate`. Each maps one-to-one onto a reconciliation-table line.
  This module has no `scheduled` rows (no `@Scheduled` method — the update pattern other modules
  use does not apply to a GUI that is only rendered on open/click, not on a timer), no
  `placeholder` rows (it consumes PlaceholderAPI variables inside button/menu text via
  `PlaceholderAPI#setPlaceholders`, it does not register its own expansion), no `persistence` rows
  (no `@Table`/`DataOperator` usage anywhere in this module's source — grepping this module's
  `src/main/java` for `@Table`, `DataOperator`, and `getOperator` each returns 0 hits; nothing a
  player does with a menu survives a restart except the menu *definition* files themselves, which
  are operator-authored content, not runtime state), and no `gate` rows (0 `@ConditionalOnConfig`
  sites) — all four Kinds stay in the vocabulary for cross-repository consistency even though none
  appears below.
- **Tier**, exactly three: `player`, `admin`, `internal`. Judged from what the feature is for, not
  from whether it carries a permission string.
- **Manual**, exactly three: `detailed`, `brief`, `none`.
- **Target**, exactly four: `player`, `console`, `both`, or `n/a` — the first three read straight
  off `@CmdTarget` for a `command` row; it is a property, not a tier. `n/a` is for every other Kind
  (`config`, `event`, `gui`) — the concept of "who this targets" does not apply to a config key or
  a GUI render pass the way it applies to a command.
- **Permission:** the literal node string, `none`, or `n/a`, each optionally suffixed with the
  literal text `(requireOp=true)` when the row's class-level `@CmdExecutor` carries that flag.
  Neither of this module's mechanisms sets `requireOp = true` — `MenuCommands`'s class-level
  `@CmdExecutor(permission = "ultikits.menu.use")` declares no `requireOp`, so no row below carries
  that suffix. **Repository extension of the suffix grammar:** `ultimenu.menu.reload` is gated by
  TWO independent permission checks that are not the same mechanism — the class-level
  `ultikits.menu.use` (framework-validated: Bukkit-registered via `CommandManager
  .registerCommandDirect`'s `command.setPermission(...)`, and re-checked by `PermissionValidator`)
  AND a second, hand-written `sender.hasPermission("ultikits.menu.admin")` check inside
  `MenuCommands#onReload` itself — a plain `if` statement, not a `@CmdMapping(permission = …)`
  declaration, so it is invisible to Bukkit's own tab-completion filtering and to
  `PermissionValidator`'s method-level branch (contrast `UAT-CHECKLIST.md`'s note on
  `PermissionValidator`'s two enforcement paths in the framework's own `FEATURES.md`/checklist,
  which this module's `reload` command deliberately does not use). This row's Permission cell
  states both, connected by ` + ` and marking the hand-written one:
  `ultikits.menu.use + ultikits.menu.admin (hand-checked, not framework-validated)`. `n/a` is for
  every Kind that is not `command`.
- **Source:** `ClassName#member` — the class and member that actually reads or applies the
  feature — for every Kind, `config` included. The 29 `menu-definition` config rows all cite
  `MenuServiceImpl#parseMenuFile`, `#readButtons` or `#parseButton` (whichever method actually reads
  that key) — except the removed `command` key, which is read only to report that it is still
  present and so cites `MenuServiceImpl#warnIfRemovedKeysPresent` (called from `parseMenuFile`) —
  never a bound field, because there is no bound field for any of them.
- **Row order:** by section, then by ID ascending within the section.
- **No manual prose:** no troubleshooting column, no explanatory paragraphs, no draft page text. A
  hazard noticed while reading becomes a negative checklist row or a filed issue, not a note here,
  except where a feature's actual runtime behaviour genuinely diverges from what it appears to do
  (a dead key, an untranslated string) — that fact is itself part of "what the feature does" and is
  stated here as a plain, sourced observation, with the filed issue number, never as advice on how
  to fix it.

### Reconciliation command family

The canonical form for counting an annotation site across this repository's real sources:

```bash
find <repo-root> -path '*/src/main/java/*' -name '*.java' -not -path '*/target/*' \
  -not -path '*/.worktrees/*' -print0 | xargs -0 grep -nE '^[[:space:]]*@AnnotationName\b' | wc -l
```

This module is a single-root, single-file-per-class Maven project (19 files under `src/main/java`,
no worktree directory, no javadoc/string-literal false positive found for any annotation kind
measured below), so none of the three traps this command family defeats (multi-root layout, git
worktrees, javadoc/string mentions) actually changes any count for this repository — the same
robust command is still used, because it must work unmodified across all 18 repositories.

**Positive control:** the line-start form returns `@CmdExecutor` = 1, `@CmdMapping` = 4,
`@EventListener` = 1 (class), `@EventHandler` = 1 (handler method), `@Scheduled` = 0,
`@ConditionalOnConfig` = 0, `@ConfigEntity` = 1 (class), `@ConfigEntry` = 1 — confirmed by reading
`MenuCommands.java` directly (4 `@CmdMapping` sites at lines 49, 71, 85, 106: `<name>`,
`open <name>`, `list`, `reload`), `ItemBindListener.java` (1 `@EventHandler` site at line 64:
`onPlayerInteract`), and `MenuConfig.java` (1 `@ConfigEntry` site at line 14: `click_cooldown_ms`)
directly, not by trusting the count alone. Four static command rows match the four `@CmdMapping`
sites. One additional dynamic command-format row describes `open-command`: its per-file instances
are registered through Bukkit, not through annotation sites. The `@ConfigEntry` line is also
intentionally unbalanced: 1 annotation site against 30 definition/config rows below
(1 for `click_cooldown_ms` itself, plus 29 `menu-definition` rows)
— the reason is stated once, here and in that pull request table: this module's real
configuration surface is a runtime-parsed menu-definition format that no annotation binds, see the
Conventions entry above.

## Menu Commands

`MenuCommands` — class-level `@CmdExecutor(permission = "ultikits.menu.use", description =
"menu.command.description", alias = {"menu"})`, `@CmdTarget(BOTH)`. Per-command target and sender-type handling is inconsistent
by design across the four mappings (see each row's own note), the same pattern the framework's own
`FEATURES.md` and `Modules/UltiChat/FEATURES.md` document for their own wildcard-vs-exact-literal
command classes. `ultikits.menu.use` reaches the two opening
mappings twice over: Bukkit rejects the command without it, and `MenuAccess#allowOpen` then
requires it again before the GUI is built. That is deliberate and is not a second node — the
framework gate protects this one class, while the module's rule has to hold for the bound-item
and `open-menu` paths too, which do not pass through it (see
`ultimenu.config.menu-definition.permission`).
The framework resolves the command's description key from the module's `Messages` catalogue
when registering the command: `Menu management command` with an English server locale.
Before `UltiKits/UltiMenu#11` was fixed the description was a Chinese sentence with no `lang/en.json`
entry, so it stayed Chinese under every language, as did `ultimenu.menu.quick-open`'s console refusal.

**Note on `/menu help` and bare `/menu`:** the framework registers its help route separately from
the module's mappings. `MenuCommands#handleHelp` sends a header and four command lines through
`Messages`, so `/menu help` follows the recipient locale (exercised by `ultimenu.i18n.language` in
`UAT-CHECKLIST.md`); before 6.3.0 these five lines were fixed Chinese text. The static command-row count is fixed at
exactly 4 (matching the 4 real `@CmdMapping` sites 1:1), with no added short-circuit-only row, the
same deliberate scope decision `Modules/UltiChat/FEATURES.md` records for its own `help`
short-circuits.

**Note on the reserved-name guard in `onQuickOpen`:** the method returns early, doing nothing, if
`name` case-insensitively equals `list`, `reload`, `open`, or `help` — a defensive guard against
the wildcard `<name>` mapping treating a command name as a menu name. The framework's Brigadier
tree gives an exact literal such as `list` priority over the argument node.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultimenu.menu.list | List every loaded menu's file name and (color-translated) title | command | `/menu list` | ultikits.menu.use | both | player | brief | MenuCommands#onList |
| ultimenu.menu.open | Open a named menu by its file-stem name, refusing a console sender before doing any work (the command returns the framework's standard player-only reply) | command | `/menu open <name>` | ultikits.menu.use | player | player | brief | MenuCommands#onOpen |
| ultimenu.menu.quick-open | Shorthand for `ultimenu.menu.open`: open a named menu directly as `/menu <name>`. Both routes are reachable from the console only to preserve their player-only refusals; neither suggests menu names there. This route sends the module's `Only players can open menus!` in English, rather than the framework's standard message; see `ultimenu.menu.quick-open.neg-console` in `UAT-CHECKLIST.md` | command | `/menu <name>` | ultikits.menu.use | both | player | brief | MenuCommands#onQuickOpen |
| ultimenu.menu.reload | Reload every menu definition file from disk (see `ultimenu.config.menu-definition.*` below for what "definition" covers) and report the new menu count. Menus that players already have open no longer run their buttons (see `ultimenu.menu.button-click`). Gated by TWO permission checks — see this row's own Permission cell for the mechanism split | command | `/menu reload` | ultikits.menu.use + ultikits.menu.admin (hand-checked, not framework-validated) | both | admin | brief | MenuCommands#onReload |

## Dedicated Menu Commands

Dynamic command-format rows are not `@CmdMapping` sites. Their Target comes from the explicit
sender check in `MenuCommandRegistry.MenuCommand#execute`, and permission from its Bukkit base
permission plus the existing `MenuCommands#onOpen` / `MenuAccess#allowOpen` route.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultimenu.menu.bound-command | Register one player-only, zero-argument command per explicit `open-command` binding, including `ultimenu:<label>` fallback; arguments print localized usage, console gets the existing player-only refusal, and no argument completions are offered. Load/reload replaces bindings, including renamed/deleted/invalid files and removed keys; container destruction on uninstall removes only exact owned command instances and all their map entries, disabling stale references. Online players receive an updated command tree. All duplicate requests are refused with every source filename; `menu` is reserved even before framework registration; a pre-existing bare or fallback command is refused with file and owner diagnostics. Menus themselves remain usable by other paths. A binding added by `/menu reload` is suggested to online players and runnable at once, and a removed one is no longer suggested (`UltiKits/UltiMenu#44`) | command | `/<open-command>` or `/ultimenu:<open-command>` | ultikits.menu.use (+ target menu permission when set) | player | player | detailed | MenuCommandRegistry#replace / MenuCommandRegistry.MenuCommand#execute / MenuServiceImpl#unregisterMenuCommands |

## Item Binding

`ItemBindListener` — a single `@EventHandler` on `PlayerInteractEvent`, checked against every
loaded menu's `bind-item`/`bind-name`/`bind-lore` fields (see the `menu-definition` config rows
below) on every right-click. Main-hand is checked before off-hand; the first matching menu (in
undefined `HashMap` iteration order — `MenuServiceImpl#menus` is a plain `HashMap`, not a
`LinkedHashMap`) wins if two menus somehow declare the identical bind item/name/lore combination.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultimenu.itembind.trigger | Right-click (air or block) while holding an item matching a loaded menu's `bind-item` type, and (if configured) its `bind-name`/`bind-lore` after color-code translation and stripping, cancels the interaction and opens that menu — provided the holder passes `MenuAccess#allowOpen`, the one access rule all three open paths share: `ultikits.menu.use` plus the menu's own `permission` key when it sets one. A holder who does not pass it gets a refusal message and no menu, and the interaction is still cancelled, so the item is not used as an ordinary item either | event | right-click while holding a bound item, main hand checked first, then off hand | ultikits.menu.use (+ the target menu's own `permission` key when it sets one) | n/a | player | brief | ItemBindListener#onPlayerInteract |

## GUI Rendering

Chest menus use the inventory grid. Each file with `style: modern` uses a dialog with
at most eight options per page. The two views call the same button handler. Modern
menus also recheck access to the current page. Their cooldown starts at action
delivery and the framework guards repeated clicks during redraw. With the default
`close-on-click: true` and no destination, the menu closes before dispatch. Earlier
cancellation skips dispatch and requests a refund for a paid command. Online players
see the refund outcome in chat. A button that keeps the menu open or links to another
menu can cover a dialog opened directly by a command. Returning from
a modern submenu restores the original page without dispatching its commands again.

The GUI package
is excluded from this module's existing JaCoCo `check` gate and is the primary
demonstration of the pixel evidence channel: nothing about
"does the menu look right" is answerable at the protocol layer. Every button placed in the GUI
carries its own click handler assembled from the button's own configuration (see the
`menu-definition` `buttons.*` config rows) — permission, price, player/console commands,
close-on-click, and an optional sub-menu link. Once the framework starts the button action,
the order is: debounce → the menu is still the loaded one → button permission → resolve and authorise the sub-menu (if the
button sets `open-menu`) → check that every command exists (if the button has a `price` above 0)
→ economy → close the chest if requested or navigating →
player commands → console commands → open the sub-menu if requested. Two distinct permission
checks appear in that list: the BUTTON's own `permission` key, which gates clicking the button,
and `MenuAccess#allowOpen` against the menu being ENTERED, which gates the navigation. **Every
refusal precedes every irreversible effect**, which is why the sub-menu is resolved and judged
before the charge. Commands can have irreversible effects, and each of the five refusals — menus
reloaded since this one was opened, button permission, sub-menu not found, sub-menu not permitted, command not found — is decided from state
the click does not change. Before this was corrected, a button with a `price` and an `open-menu` charged for a
navigation it then refused (`UltiKits/UltiMenu#20`). The debounce is deliberately outside that
rule and stays first: consuming it on a refused click is what keeps a refusal from being
spammable.

Every load of the menu files (`/menu reload`) creates new menu definitions. A click in a menu opened before that
is refused, whether or not its file changed or still exists: nothing is charged, no command runs, no sub-menu opens,
the menu closes and the player is asked to open it again. A click that was charged before the reload still
runs its commands once and is not refunded. If its sub-menu was reloaded in the meantime, for example by one of
those commands, the sub-menu does not open and the player gets the same message.

If the economy provider returns `null` or throws while formatting a price, the deduction and insufficient
balance notices and the offline refund log show the numeric amount (for example, `15.00`).
Missing price text does not block command execution or a refund attempt. The economy
provider can still refuse the deposit.

If a player or console command throws on a paid click, UltiMenu stops the remaining commands
and skips any sub-menu. It attempts one full refund even after partial delivery. **Actions that
already ran are not undone.** The player sees whether the refund was confirmed. If the provider
refuses the deposit or throws, the player is asked to contact an administrator. Check the balance
before making a manual adjustment. The warning identifies the menu, button, player and command
label without command arguments. Both `close-on-click` settings use this policy (#58).

A click on a button with a `price` above 0 is refused before the charge if the server does not have one of
its player or console commands (`UltiKits/UltiMenu#85`). Nothing is charged, no command runs, no sub-menu
opens and the menu stays open. The player is told that the button is not available. The console logs one
warning per refused click with the menu, button, player and missing command names, without arguments.
The name is the first word of the command after its placeholders are expanded, and must match exactly,
as it does when Paper runs it: `Say` and `/say` are not `say`. Aliases and names with a namespace, such as
`minecraft:say`, count as existing. So does a command that its sender may not use. For this check,
placeholders are expanded only when the command name itself contains one, and the expanded
command is the one that runs.

If a command returns `false`, the console logs one warning with the menu, button, player and command
label, and the remaining commands still run. The price is kept (`UltiKits/UltiMenu#85`). On Paper this
covers a command that its sender may not use and, on a free button, one that does not exist. Paper hides
the result of a plugin command that ran, so a command that only refuses its sender, such as a player-only command sent from
the console, is not logged.

If unload rejects the command task for a button that keeps the menu open, no commands run.
The module attempts to refund the price once, immediately if the global scheduler also
rejects the refund task (UltiKits/UltiMenu#63).

For chest menus the framework also suppresses a second left click on the same occupied
slot within 250 ms and does not dispatch double-click events on menu icons. Right clicks
are not subject to that extra filter, but all button actions still share `click_cooldown_ms`
(200 ms by default, 50–5000 ms). Players can arrange their own items below the display grid;
the icons are copies, not items players can take. The framework queues button actions until
the next UI tick. Closing the menu before an action starts discards it entirely: no Vault
withdrawal and no player or console commands, even if the button has a price and commands.
The cooldown runs between the server's inventory-click events, not between those queued actions,
so waiting for a tick neither shortens nor lengthens it (`UltiKits/UltiMenu#77`). While the server
is too busy to read packets, clicks wait and their events fire late; a second click held up with
the first can then still fall inside the cooldown. It is ignored and nothing is charged. If only
the second click is held up, its wait counts towards the cooldown. When several left clicks on one
slot wait for the same tick, the cooldown starts from the last. If another plugin cancels a click
before the grid sees it, a later click on that slot in the same tick can take the cancelled click's
time, so the cooldown can end early by the time between the two and allow another charge.
A menu opened for the clicking player while a button runs its commands or opens its sub-menu
continues that cooldown (`UltiKits/UltiMenu#79`). This covers `open-menu`, `/menu <name>`, a dedicated
`open-command` and a button that reopens its own menu. A command that opens the menu on a later
tick, or a menu the player opens in any other way, starts without a cooldown.
If the Vault provider throws while formatting a price, the deduction or insufficient-balance
notice shows the plain number. A paid click still proceeds to command delivery or refund.
A button that keeps the menu open runs its commands on the player's next tick. If the player
leaves first, the commands do not run. For a paid click, the module attempts a refund when
safe and logs the outcome with the player, amount and menu (`UltiKits/UltiMenu#50`).
If no economy is available at refund time, the console identifies the player, amount and
menu and reports that no refund was attempted. Reconcile the account in this case, on a
refused deposit or when the log requests a manual refund.
If the provider throws, check the balance before issuing any credit because the deposit may
already have succeeded.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultimenu.menu.button-click | Handle a click on a placed button: a per-GUI-instance click debounce (`click_cooldown_ms`, shared across every button in that open inventory, not per-button, and continued in a menu the click opens), a check that the menus were not reloaded since this one was opened, a button-level permission check, then — for a button that sets `open-menu` — resolution of the target menu and the access check on it, then, if `price` > 0, a check that all the button's commands exist, and only then a Vault economy charge, followed by the button's configured player commands (as the clicking player) and console commands (as console), with `{player}` substituted first, in the order listed. If a player task retires, only the next global tick can safely issue the refund. If unload prevents that tick or the fallback runs off the server thread, the log gives the account and amount for manual recovery. For a refund of skipped commands, the success and refusal logs say the commands did not run when the provider formats the amount normally. The framework supplies a two-decimal fallback if the provider cannot format the amount. Commands run outside the inventory-click event and after the chest has closed when this button closes it. The sub-menu step sits where it does deliberately: every access refusal is decided before charging or dispatching commands (see this section's preamble) | gui | click a placed button inside an open custom menu | n/a | n/a | player | brief | MenuActions#click |
| ultimenu.menu.render | Show chest buttons in their declared slots, with `{player}`, optional PlaceholderAPI expansion, `&` color codes and legacy italics in names and lore, and custom model data when set. Without PlaceholderAPI, `%...%` tokens remain literal. Permissions are checked by the opening route before the screen is built | gui | open any menu (`/menu <name>`, `/menu open <name>`, or a bound item) | n/a | n/a | player | brief | MenuScreens#open, CustomMenuGui#build |
| ultimenu.menu.submenu-open | `open-menu` closes the parent and opens the named menu after the button's configured commands. Navigation takes precedence over `close-on-click`. Modern dialogs keep a return path to modern parents. Like command and bound-item opening, it checks `ultikits.menu.use` and the destination's own `permission`, never the parent's. A missing or forbidden destination leaves the parent open and triggers neither charging nor commands. A destination reloaded after the click was accepted is not opened, and the player is asked to open the menu again | gui | click a button configured with `open-menu` | ultikits.menu.use (+ the sub-menu's `permission` when set) | n/a | player | detailed | MenuActions#click |
| ultimenu.menu.modern | Automatically arrange ordinary and featured cards, repeat section headings, show locked options, price and command outcomes, substitute missing icons, paginate text and allow a return to the original page. Plain dialogs carry the same information and actions. | gui | Open a file with `style: modern` | ultikits.menu.use (+ menu permission) | n/a | player | detailed | MenuScreens#open, ModernMenu#select, MenuPanel#draw, MenuPages#pack, MenuArt#icon, MenuView#buildPlain |

## Configuration

### Framework-bound (`@ConfigEntity`/`@ConfigEntry`)

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultimenu.config.config.click_cooldown_ms | Global per-GUI-instance click debounce, shared by every button in one open menu (not one debounce timer per button) and continued in a menu that a button opens | config | `config/config.yml: click_cooldown_ms (default: 200, range 50-5000)` | n/a | n/a | admin | brief | MenuActions#click |

### Menu-definition format (runtime-parsed, not annotation-bound)

The 29 rows cover 15 menu settings (including the removed `command` key), two
section fields and 12 button settings. A section uses the same button format as
the top-level map. Modern menus ignore chest `size` and `position`. The parser
warns on unknown modern keys. See [Modern menus](docs/modern-menus.md) for defaults
and recovery behavior. New installations include a localized `quick.yml` alongside
the chest example.

The shipped example is copied into a `menus/` folder the module creates on its first start, in the
console's language: `fallback-language`, or `language` when that is `auto`. When both
are `auto`, the default, the framework goes by the server's system time zone: Chinese for `Asia/Shanghai`,
`Asia/Urumqi`, `Asia/Hong_Kong`, `Asia/Macau` and their aliases, English for any other. The jar ships `menus/en/example.yml` (title `Menu - {player}`) and
`menus/zh/example.yml` (title `菜单 - {player}`), which define the same menu apart from their text. A
regional language such as `zh-CN` gets the example of its base language (`UltiKits/UltiMenu#83`), and a
language with no example gets the English one. Every button in the example works without another plugin
or menu file (`UltiKits/UltiMenu#84`). An existing `menus/` folder is never touched, so a
`language` switch never rewrites a menu file already on disk (`MenuServiceImpl#copyExampleMenu`; before
`UltiKits/UltiMenu#26` the one shipped example was English under every language).

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultimenu.config.menu-definition.style | Only `modern` opens a dialog. Other nonempty values warn and use a chest. | config | `menus/<name>.yml: style (default: chest)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.subtitle | Optional second line under the title. | config | `menus/<name>.yml: subtitle (default: absent)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.info | Optional right-aligned display text, refreshed on redraw. | config | `menus/<name>.yml: info (default: absent)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.theme | Select snow, apricot, blossom, mint or a quoted RGB hex color. | config | `menus/<name>.yml: theme (default: snow)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.scene | Select lift, harbor, grove or none. Long headings take precedence. | config | `menus/<name>.yml: scene (default: lift)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.text | Wrapped help or rules. Valid buttons take precedence. | config | `menus/<name>.yml: text (default: empty)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.sections | Named groups in declaration order after any top-level buttons. | config | `menus/<name>.yml: sections (default: empty)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.sections.title | Optional group heading, repeated on continued pages. | config | `menus/<name>.yml: sections.<id>.title (default: absent)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.sections.buttons | Group buttons with independent IDs in file order. | config | `menus/<name>.yml: sections.<id>.buttons (default: empty)` | n/a | n/a | admin | brief | MenuServiceImpl#readButtons |
| ultimenu.config.menu-definition.buttons.featured | Give this action a full row and a ticket stub when the price fits. | config | `menus/<name>.yml: buttons.<id>.featured (default: false)` | n/a | n/a | admin | brief | MenuServiceImpl#readButtons |
| ultimenu.config.menu-definition.bind-item | Item type (Bukkit `Material` name, case-insensitive) that, held in either hand, triggers opening this menu on right-click; an unrecognized material name is ignored with a warning (parsed as absent, `bindItem` stays `null`, no binding for that menu) | config | `menus/<name>.yml: bind-item (default: unset — no binding)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.bind-lore | A single string that must appear as a substring of at least one (color-stripped) lore line on the held item for the bind to trigger; unset means lore is not checked. A list, a block or an unquoted date is reported and its converted text is still used; no item is likely to match that text, so the item does not open the menu (`UltiKits/UltiMenu#98`) | config | `menus/<name>.yml: bind-lore (default: unset — lore not checked)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.bind-name | The held item's (color-stripped) display name must exactly equal this value for the bind to trigger; unset means display name is not checked. A list, a block or an unquoted date is reported and its converted text is still used; no item is likely to match that text, so the item does not open the menu (`UltiKits/UltiMenu#98`) | config | `menus/<name>.yml: bind-name (default: unset — name not checked)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.buttons.close-on-click | Whether clicking this button closes the inventory afterward — ignored when the button also sets `open-menu` AND that target menu exists, since a sub-menu link closes-then-reopens in that case regardless of this key's value; if the target menu does NOT exist, `handleButtonClick` returns after the refusal message without calling `closeInventory()` at all, so the CURRENT inventory stays open and this key's value is moot for a different reason (see `ultimenu.menu.submenu-open.neg-not-found`). A value other than `true` or `false`, such as `"false"`, is reported and read as `true` (`UltiKits/UltiMenu#91`) | config | `menus/<name>.yml: buttons.<id>.close-on-click (default: true)` | n/a | n/a | admin | detailed | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.console-commands | Console commands dispatched on click, `{player}` replaced with the clicking player's name and PlaceholderAPI-resolved ONLY IF PlaceholderAPI is installed (softdepend, see `ultimenu.menu.render`'s own note — `{player}` always resolves regardless), run via `Bukkit#dispatchCommand` against the console sender on the main thread on the next server tick (not synchronously in the click handler). A single line of text is one command; blank text, like an omitted key, is no command. Loading and reloading warn and skip a button, free or paid, whose value has another type or several lines, or whose list holds a mapping, a list or another entry that is not a command, such as the unquoted `- say Rules: be nice` (`UltiKits/UltiMenu#90`). Numbers and `true`/`false` in a list are read as text. Blank entries in a list are ignored | config | `menus/<name>.yml: buttons.<id>.console-commands (default: empty list)` | n/a | n/a | admin | none | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.custom-model-data | Custom model data applied to the button's item; `0` (the default) means none is applied — `ItemMeta#setCustomModelData` is only called when this value is greater than zero. A value that is not a number, such as `"7"`, is reported and read as `0` (`UltiKits/UltiMenu#91`) | config | `menus/<name>.yml: buttons.<id>.custom-model-data (default: 0 — none applied)` | n/a | n/a | admin | none | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.item | The button's item material (Bukkit `Material` name, case-insensitive); required — a button whose `item` is missing, or names an unrecognized material, is skipped entirely (a warning is logged, no button placed for that entry) | config | `menus/<name>.yml: buttons.<id>.item (required, no default)` | n/a | n/a | admin | brief | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.lore | The button's item lore lines, `&`-color-coded and placeholder-resolved when rendered — PlaceholderAPI tokens ONLY IF PlaceholderAPI is installed (see `ultimenu.menu.render`'s own note; `{player}` always resolves regardless). A value that is not a list, and a list entry that is not plain text, such as the unquoted `- Price: 100`, is reported and left out (`UltiKits/UltiMenu#91`) | config | `menus/<name>.yml: buttons.<id>.lore (default: empty list)` | n/a | n/a | admin | none | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.name | The button's item display name, `&`-color-coded and placeholder-resolved when rendered (PlaceholderAPI tokens ONLY IF installed, see `ultimenu.menu.render`); if empty or unset, the item's default (material) name shows instead. A list, a block or an unquoted date is reported and its converted text is still used, so the button shows that text (`UltiKits/UltiMenu#98`) | config | `menus/<name>.yml: buttons.<id>.name (default: unset)` | n/a | n/a | admin | none | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.open-menu | Name of another loaded menu to open (closing the current one) when this button is clicked, instead of running the close-on-click behaviour; a name that does not match any loaded menu produces a refusal message and the current menu stays open. A list, a block or an unquoted date is reported and its converted text is still used, so clicking gives the refusal for a menu that does not exist (`UltiKits/UltiMenu#98`) | config | `menus/<name>.yml: buttons.<id>.open-menu (default: unset — no sub-menu link)` | n/a | n/a | admin | brief | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.permission | Permission node required to click this specific button; unset or empty means any viewer of the menu may click it. This is a different check from the menu-level `permission` key: this one gates clicking a button, that one gates opening a menu. Whichever of the three paths a viewer arrived by, the menu-level key has already been applied to the menu he is looking at (`MenuAccess#allowOpen`), so an unset button-level `permission` now means "anyone who was allowed into this menu may click this button" on every path alike. Before `UltiKits/UltiMenu#15` was fixed that was not true of a viewer who arrived via another menu's `open-menu` button, for whom this menu's own key had never been checked. A list, a block or an unquoted date is reported and its converted text is still used, so players are still refused (`UltiKits/UltiMenu#98`) | config | `menus/<name>.yml: buttons.<id>.permission (default: unset — no button-level check)` | n/a | n/a | admin | detailed | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.player-commands | Commands dispatched as the clicking player (`Player#performCommand`), `{player}` replaced with the player's own name and PlaceholderAPI-resolved ONLY IF PlaceholderAPI is installed (see `ultimenu.menu.render`'s own note; `{player}` always resolves regardless), executed on the next server tick through `runTask`, in the order listed, after the click and after the menu has closed, like `console-commands` (placeholders are resolved at click time; not inside the click handler, because a module command now runs its body at dispatch, and a menu it opens inside the click would be closed by the button's own close, UltiKits/UltiMenu#28). A single line of text is one command; blank text, like an omitted key, is no command. Loading and reloading warn and skip a button, free or paid, whose value has another type or several lines, or whose list holds a mapping, a list or another entry that is not a command, such as the unquoted `- say Rules: be nice` (`UltiKits/UltiMenu#90`). Numbers and `true`/`false` in a list are read as text. Blank entries in a list are ignored | config | `menus/<name>.yml: buttons.<id>.player-commands (default: empty list)` | n/a | n/a | admin | none | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.buttons.position | The button's inventory slot index (0-based, within the menu's total `size` slots). Loading and reloading warn and skip buttons with quoted, fractional or out-of-range positions; the warning shows a quoted value in its quotes (`UltiKits/UltiMenu#86`). Only an omitted position defaults to zero. Rendering also skips invalid slots in programmatic menus | config | `menus/<name>.yml: buttons.<id>.position (default: 0)` | n/a | n/a | admin | brief | MenuServiceImpl#parseButton / MenuServiceImpl#parseMenuFile / CustomMenuGui#build |
| ultimenu.config.menu-definition.buttons.price | Vault currency amount withdrawn from the clicking player before running the button's commands; `0` (the default) skips the economy check entirely — no Vault dependency, no balance check, for a free button. Loading and reloading warn and skip a button whose price is present but not a finite number, such as `"500"`, `$500`, `1,000`, `.nan` or `.inf` (`UltiKits/UltiMenu#87`). A negative number charges nothing, like `0` | config | `menus/<name>.yml: buttons.<id>.price (default: 0.0 — no charge)` | n/a | n/a | admin | brief | MenuServiceImpl#parseButton |
| ultimenu.config.menu-definition.command | Removed in 6.3.0 (`UltiKits/UltiMenu#12`). The key used to be parsed and stored on the menu definition and read by nothing — no command was ever registered from it, so a value such as the old shipped example's `servermenu` never created a `/servermenu` command. It is no longer parsed into the menu definition, and the shipped `menus/example.yml` no longer sets it. Without the new opt-in, a menu opens through `/menu <name>`, `/menu open <name>`, a matching bound item, or another menu's `open-menu` button (see `ultimenu.menu.submenu-open`); an explicit new `open-command` opt-in provides a dedicated command (`UltiKits/UltiMenu#23`), without reactivating this legacy key. The parser still reads the key for one purpose: when a menu file carries it at the top level with a value, every load of that file — each start and each `/menu reload`, before the file's own validation, so also for a file that then fails to load — logs one WARNING — under `language: en` it contains `UltiMenu: 'command' in <that file's path> no longer has any effect and can be deleted from the file` (the line comes from the language catalogue, so under `language: zh` it is Chinese, still naming `'command'` and the path) — which also names where a menu is opened instead and cites `UltiKits/UltiMenu#23` and `UltiKits/UltiMenu#12`. One line per file that carries the key; nothing for a file that does not. It does not fire on `/ul reload`: that runs the framework's own reload, which never re-parses menu files, so only a start or `/menu reload` shows it. That trigger is why this report is catalogued on the key's own row rather than as a `lifecycle.removed-key-warning` row like the other modules', whose checks do run on `/ul reload`. Not seen: a key written with no value or a YAML null (`command:`, `command: null`, `command: ~`), which Bukkit's loader drops and which always read back as absent; and a `command` key nested under a button, which is not this key | config | `menus/<name>.yml: command (removed — no effect; a file still carrying it is reported at every load)` | n/a | n/a | admin | detailed | MenuServiceImpl#warnIfRemovedKeysPresent |
| ultimenu.config.menu-definition.open-command | Optional dedicated command label: ASCII letter followed by at most 31 ASCII letters/digits/underscores/hyphens, normalized to lowercase with Locale.ROOT, no slash/namespace/whitespace. Absent/null/empty disables it; any other type or invalid value warns with key and actual filename and disables only the binding. The legacy `command` key stays inert and its warning now directs operators to this explicit opt-in. Examples contain only a commented binding; existing files are never rewritten | config | `menus/<name>.yml: open-command (default: absent — no binding)` | n/a | n/a | admin | detailed | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.permission | Permission required to open this menu. Read here by `MenuServiceImpl#parseMenuFile`; applied by `MenuAccess#allowOpen`, which is the single rule all three open paths call before the GUI is constructed — the command paths (`MenuCommands#openMenuByName`), the bound-item path (`ItemBindListener#tryOpenMenuForItem`), and a parent menu's `open-menu` button (`MenuActions#click`). That rule is `ultikits.menu.use` AND this key when it is set, so an unset or empty key means "any player holding `ultikits.menu.use`", never "any player at all". The two refusals are different lines: a missing `ultikits.menu.use` gives `menu.error.no_permission_base`, which names that node ("You don't have permission to open this menu: you need ultikits.menu.use."), and a missing per-menu node gives `menu.error.no_permission_open` ("You don't have permission to open this menu!"), so an operator can tell which one to grant (`UltiKits/UltiMenu#21`). Before `UltiKits/UltiMenu#14` and `UltiKits/UltiMenu#15` were fixed the three paths disagreed: only the command path required `ultikits.menu.use` (through `MenuCommands`'s class-level `@CmdExecutor`, which gates that class and nothing else), the bound-item path checked this key alone, and the `open-menu` path checked neither. A list, a block or an unquoted date is reported and its converted text is still used, so players are still refused (`UltiKits/UltiMenu#98`) | config | `menus/<name>.yml: permission (default: unset — no per-menu check beyond the base node, on any path)` | n/a | n/a | admin | detailed | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.size | Inventory row count × 9, validated to be 9-54 and an exact multiple of 9; a file with an invalid size is rejected entirely (logged warning, the whole menu fails to load — no partial load). A value that is not a number, such as `"54"`, is reported with the value and the positions that remain valid, and the menu loads with 27 slots (`UltiKits/UltiMenu#91`) | config | `menus/<name>.yml: size (default: 27, valid range 9-54, multiple of 9)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |
| ultimenu.config.menu-definition.title | The menu's inventory title, `&`-color-coded and `{player}`-resolved before display; a PlaceholderAPI token resolves ONLY IF PlaceholderAPI is installed (see `ultimenu.menu.render`'s own note). A list, a block or an unquoted date is reported and its converted text is still used, so the menu shows that text (`UltiKits/UltiMenu#98`) | config | `menus/<name>.yml: title (default: unset — shown as the language file's default title, Menu under language: en and 菜单 under language: zh, resolved each time the menu is shown)` | n/a | n/a | admin | brief | MenuServiceImpl#parseMenuFile |

## Language

Every chat line, the command description, the menu service's display name, the default menu title
and every console line this module writes goes through the framework's `Messages` service.
With `language: auto`, replies and default titles follow the viewer; console and log text use
`fallback-language` in `plugins/UltiTools/config.yml`. Keys are ASCII
(`menu.list.header`); two JUnit guards (`UltiMenuLanguageCatalogueTest`,
`UltiMenuCjkLiteralScopeTest`) fail the build when a key is missing from either catalogue or Chinese
text appears outside one. Text an operator writes into `menus/*.yml` (titles, button names, lore) is
the operator's own content and is shown as written.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultimenu.i18n.language | Module chat, command description, default title and console text are rendered from `messages/en.yml` or `messages/zh.yml` | config | framework `config.yml: language` and `fallback-language` | n/a | both | admin | none | `messages/en.yml`, `messages/zh.yml`, `Messages` |
