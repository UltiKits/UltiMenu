# Changelog

All notable changes to this project are documented in this file.
Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

本文件记录本项目的所有重要更改，格式基于 [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)。

## [5.1.0] - 2027-01-01

UltiMenu 5.1.0 requires UltiTools-API 7.15.0 or later. To upgrade from 5.0.0, stop the server,
back up your configuration and data, replace the UltiMenu JAR and restart the server.
Your settings and saved data need no changes. If upgrading from an earlier version, read the 5.0.0 section first.

- Newly generated classic example menus use the default chest title color. The shorter titles
  `Menu - {player}` and `菜单 - {player}` leave more room for the player’s name.
  Existing menus, including customized titles and colors, stay unchanged.

UltiMenu 5.1.0 需要 UltiTools-API 7.15.0 或更高版本。从 5.0.0 升级时，请先停服，备份配置和数据，
替换 UltiMenu JAR 后再启动。设置和已保存的数据均无需改动。从更早版本升级时，请先阅读 5.0.0 一节。

- 新生成的经典示例菜单使用箱子默认标题颜色。英文标题缩短为 `Menu - {player}`，中文标题缩短为
  `菜单 - {player}`，为玩家名留出更多空间。已有菜单保持不变，自定义标题和颜色不会被覆盖。

## [5.0.0] - 2026-12-31

UltiMenu 5.0.0 requires UltiTools-API 7.15.0 or later. Stop the server and back up
your configuration and data. Replace both the UltiTools and UltiMenu JARs, then start the server.
No settings or saved data need migration from 4.0.3. If you skipped any releases, first
read the sections you missed in order, especially 3.0.0 and 4.0.0 when upgrading from
before 4.0.0, followed by 4.0.1, 4.0.2 and 4.0.3 in the
[upgrade history](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md).

### Modern menus

- Existing chest menus work unchanged and keep their slots. Add `style: modern` to each
  file you want to switch. [Modern menus](https://github.com/UltiKits/UltiMenu/blob/v5.0.0/docs/modern-menus.md) arrange buttons in file
  order and support automatic pagination, sections, featured buttons and text pages.
  New installations include `quick.yml`. Try it with `/menu quick`.
- **Paid buttons charge on click without a confirmation screen.**
- If a command opens another dialog, keep the default `close-on-click: true` and omit
  `open-menu` so the menu does not redraw over the new dialog.

### Optional resource pack

Once anyone on the server opens an UltiTools panel or non-form dialog for the first time,
players may see a resource pack prompt on subsequent joins. Modern menus count, but chest menus do not.
Players who decline can still use plain dialogs. To disable the prompt and use plain dialogs
for everyone, open `plugins/UltiTools/config.yml` and set `mode` under `dialog-panel` to
`"off"`. If you upgraded from an older framework and the section is missing, add it
yourself. Save the file and run `/ul reload`.

### New keys for custom translations

- `menu.economy.cancelled_refunded`, `menu.economy.cancelled_uncertain`, `menu.log.ignored`
- `menu.panel.paid`, `menu.panel.sent`, `menu.panel.failed`
- `menu.panel.failed_paid`, `menu.panel.uncharged`, `menu.panel.locked`
- `menu.panel.missing`, `menu.panel.poor`, `menu.panel.offline`
- `menu.panel.empty`, `menu.panel.later`, `menu.panel.back`
- `menu.panel.next`, `menu.panel.more`, `menu.panel.previous`
- `menu.panel.enter`, `menu.panel.select`, `menu.panel.total`
- `menu.panel.model`, `menu.panel.link`, `menu.panel.price`
- `menu.panel.leave`

### 升级说明

UltiMenu 5.0.0 需要 UltiTools-API 7.15.0 或更高版本。请先停服，备份配置和数据，
再替换 UltiTools 和 UltiMenu 两个 JAR，然后启动服务器。从 4.0.3 升级无需迁移设置或已保存的数据。
如果跳过了版本，请先按顺序阅读[更新日志](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md)中跳过的章节。
从 4.0.0 以前升级时，尤其要留意 3.0.0 和 4.0.0，再依次查看 4.0.1、4.0.2 和 4.0.3。

### 现代菜单

- 旧箱子菜单不用改，原有格位和功能照旧。要启用[现代菜单](https://github.com/UltiKits/UltiMenu/blob/v5.0.0/docs/modern-menus.md)，在每个要切换的文件里写
  `style: modern`。按钮按文件顺序自动排版、分页，支持分区、主推按钮和文字页。
  新安装附带 `quick.yml`，可用 `/menu quick` 试用。
- **点击收费按钮直接扣款，没有确认页。**
- 如果按钮命令会打开其他对话框，请保留默认的 `close-on-click: true`，并省略 `open-menu`，避免菜单刷新时盖住新对话框。

### 可选材质包

服务器上首次有人打开 UltiTools 面板或非表单对话框后，玩家再次进服时才可能看到材质包提示。
现代菜单会触发这一机制，箱子菜单不会。拒绝后仍可使用普通对话框。
要关闭提示并让所有玩家使用普通对话框，请在 `plugins/UltiTools/config.yml` 中将
`dialog-panel` 下的 `mode` 设为 `"off"`。从旧版框架升级后，如果配置中缺少这一节，请手动添加。
保存文件后执行 `/ul reload`。

### 自定义翻译新增键

- `menu.economy.cancelled_refunded`, `menu.economy.cancelled_uncertain`, `menu.log.ignored`
- `menu.panel.paid`, `menu.panel.sent`, `menu.panel.failed`
- `menu.panel.failed_paid`, `menu.panel.uncharged`, `menu.panel.locked`
- `menu.panel.missing`, `menu.panel.poor`, `menu.panel.offline`
- `menu.panel.empty`, `menu.panel.later`, `menu.panel.back`
- `menu.panel.next`, `menu.panel.more`, `menu.panel.previous`
- `menu.panel.enter`, `menu.panel.select`, `menu.panel.total`
- `menu.panel.model`, `menu.panel.link`, `menu.panel.price`
- `menu.panel.leave`

## [4.0.3] - 2026-12-25

UltiMenu 4.0.3 requires UltiTools-API 7.8.0 or later. If you skipped any of the
[3.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#300---2026-12-07),
[4.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#400---2026-12-24),
[4.0.1](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#401---2026-12-25) or
[4.0.2](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#402---2026-12-25) releases, first read
the changelog sections of the ones you skipped, in that order.

UltiMenu 4.0.3 需要 UltiTools-API 7.8.0 或更高版本。如果你跳过了
[3.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)、
[4.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)、
[4.0.1](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#401---2026-12-25) 或
[4.0.2](https://github.com/UltiKits/UltiMenu/blob/v4.0.3/CHANGELOG.md#402---2026-12-25) 中的任何一版，
请先按这个顺序阅读更新日志里跳过的那几节。

### Changed

- After `/menu reload`, a menu that a player already had open no longer runs its buttons, even if its file did not
  change. A click charges nothing, closes the menu and asks the player to open it again.
- 执行 `/menu reload` 后，玩家之前已经打开的菜单不再执行按钮，菜单文件没有改动也一样。点击时不扣款，菜单会关闭，并提示玩家重新打开。
- If the menus are reloaded after a click was accepted, for example by one of the button's own commands, the commands
  still run and the price is kept, but the button's sub-menu does not open. The player is asked to open the menu again.
- 如果点击已经生效后菜单才重载（例如由按钮自己的命令触发），命令仍会执行，价格照收，但不再打开该按钮的子菜单，并提示玩家重新打开菜单。

### Fixed

- A list, a block or a date without quotes, written where a menu file expects one line of text, is now reported. The
  console names the file, the key, the value and, for a button, the button. This covers `title`, `permission`,
  `bind-name` and `bind-lore` of a menu, and `name`, `permission` and `open-menu` of a button. Such a value is still
  turned into text and used, as before, so a menu or button with such a `permission` stays closed to players. Write the
  value on one line in quotes (#98).
- 菜单文件里应当写一行文字的地方，如果写成了列表、缩进块或没加引号的日期，现在控制台会警告，写明文件、键名和值，按钮上的键还会写明
  是哪个按钮。包括菜单的 `title`、`permission`、`bind-name`、`bind-lore`，以及按钮的 `name`、`permission`、`open-menu`。
  这样的值仍和以前一样转成文字使用，所以 `permission` 写错的菜单或按钮依然不对玩家开放。请把值加引号写在一行（#98）。
- Warnings that show a block now also show the values of a block inside it instead of `MemorySection[path=...]`. A
  name with a dot, such as `menu.vip: true`, creates such an inner block.
- 警告里显示缩进块时，块里面的块现在也会显示内容，不再显示 `MemorySection[path=...]`。带点号的名称（例如 `menu.vip: true`）
  就会产生这样的块。
- A value that contains itself through a YAML alias no longer stops all menus from loading. Such a list in one of the
  text settings above is reported and its menu still loads. Anywhere else, a file that cannot be read because of it is
  skipped with a warning and the other menus load (#98).
- 用 YAML 别名写成、包含自己的值，不再导致所有菜单都无法加载。这样的列表写在上面这些文字设置里时，只会警告，菜单照常加载；
  写在其他地方导致文件无法读取时，跳过该文件并警告，其他菜单照常加载（#98）。

## [4.0.2] - 2026-12-25

UltiMenu 4.0.2 requires UltiTools-API 7.8.0 or later. If you skipped any of the
[3.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.2/CHANGELOG.md#300---2026-12-07),
[4.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.2/CHANGELOG.md#400---2026-12-24) or
[4.0.1](https://github.com/UltiKits/UltiMenu/blob/v4.0.2/CHANGELOG.md#401---2026-12-25) releases, first read
the changelog sections of the ones you skipped, in that order.

**Check your menu files before you upgrade:**

- **Commands that never ran may start to run.** A `player-commands` or `console-commands` value written as one line
  of text, not as a list, used to be ignored. It now runs when a player clicks the button.
- **Some buttons may disappear from the menu, free ones included.** A button whose commands are written in a form that
  cannot be read is now skipped. The most common cause is a list entry that contains a colon followed by a space and
  has no quotes around it. The console names the file, the button and the key when menus load.
- **A button with a `price` may stop working if one of its commands does not exist.** The price used to be taken and the
  other commands still ran. The whole click is now refused: nothing is charged and none of the commands run.

UltiMenu 4.0.2 需要 UltiTools-API 7.8.0 或更高版本。如果你跳过了
[3.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.2/CHANGELOG.md#300---2026-12-07)、
[4.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.2/CHANGELOG.md#400---2026-12-24) 或
[4.0.1](https://github.com/UltiKits/UltiMenu/blob/v4.0.2/CHANGELOG.md#401---2026-12-25) 中的任何一版，
请先按这个顺序阅读更新日志里跳过的那几节。

**升级前请先检查菜单文件：**

- **以前没有生效的命令可能会开始执行。** `player-commands` 或 `console-commands` 写成一行文字而不是列表时，以前会被忽略，
  现在玩家点击按钮就会执行。
- **有些按钮可能会从菜单里消失，包括免费的。** 命令的写法无法识别时，现在会跳过该按钮；最常见的原因是列表里的
  命令含有冒号加空格，又没有加引号。加载菜单时，控制台会写明文件、按钮和键名。
- **带 `price` 的按钮如果有一条命令不存在，可能会不能用。** 以前会扣款，其余命令照常执行；现在整次点击都会被拒绝，
  不扣款，也不执行任何命令。

### Changed

- A button with a `price` now checks that all its commands exist before it takes the money. If the server does not
  have one of them, the click is refused: nothing is charged, none of the button's commands run, its sub-menu does
  not open and the menu stays open. The player is told that the button is not available, and the console names the
  menu, the button, the player and the missing commands. 4.0.1 took the price and only logged a warning.
  A misspelled name, a missing plugin, wrong capital letters and an extra `/` in front all count as missing (#85).
- 带 `price` 的按钮现在会在扣款前检查它的所有命令是否存在。只要有一条在服务器上不存在，这次点击就会被拒绝：
  不扣款，不执行该按钮的任何命令，不打开子菜单，当前菜单保持打开。玩家会收到按钮暂时不能用的提示，控制台写明菜单、按钮、
  玩家和不存在的命令。4.0.1 会照常扣款，只记录警告。命令拼错、插件没装、大小写不对、前面多写了 `/`，都算不存在（#85）。
- A command that exists, but that its sender may not use or that reports a failure, still costs the price and is not
  refunded. The 4.0.1 notes left open whether it should be refunded; this is now settled. Warnings for such commands
  have not changed: when a command runs but refuses its sender, such as a player-only command sent from the console,
  the server does not tell the module, so no warning is logged. Free buttons are not checked for missing commands (#85).
- 命令存在、但执行者无权使用或命令报告失败时，仍然照常扣款且不退款。4.0.1 的更新日志说是否退款尚未决定，现在就此定下。
  这类命令的警告没有变化：命令已经执行、但自己拒绝执行者时（例如由控制台执行仅玩家可用的命令），服务器不会告诉模块，因此没有警告。
  免费按钮不检查命令是否存在（#85）。
- `player-commands` and `console-commands` now accept one line of text as a single command, such as
  `console-commands: "give {player} diamond 1"`. Such a line used to be ignored without a warning, and a button with a
  `price` still took the money (#90).
- `player-commands` 和 `console-commands` 现在可以直接写一行文字，当作一条命令，例如
  `console-commands: "give {player} diamond 1"`。以前这样写会被忽略且没有警告，带 `price` 的按钮照样扣款（#90）。
- A button whose `player-commands` or `console-commands` is neither a list nor one line of text, or whose list has an
  entry that is not a command, is now skipped with a warning that names the file, the button and the key. Free buttons
  are skipped too. A common cause is a command that contains a colon followed by a space, such as
  `- say Rules: be nice`: put quotes around the whole command. Such entries used to be dropped without a warning (#90).
- 按钮的 `player-commands` 或 `console-commands` 既不是列表也不是一行文字，或列表里有不是命令的条目时，现在会跳过该按钮，
  并在警告中写明文件、按钮和键名，免费按钮也一样。常见原因是命令里有冒号加空格，例如 `- say Rules: be nice`，
  请给整条命令加引号。以前这样的条目会被直接丢掉，没有警告（#90）。
- Blank entries in a button's command list are now ignored.
- 按钮命令列表里的空白条目现在会被忽略。
- Values of the wrong type in a menu file used to be ignored without a warning. The console now names the file, the key,
  the value as written and, for a button, the button. This covers `size`, `close-on-click` and `custom-model-data`
  in quotes, such as `size: "54"`; `lore` that is not a list, or that has a line that YAML does not read as
  text, such as `- &6Price: 100` without quotes; and buttons whose settings are not written as a block below their
  name. The menu still loads with the same defaults as before. The warning about `size` also gives the positions that
  remain valid (#91).
- 菜单文件里类型不对的值，以前会被忽略且没有警告。现在控制台会写明文件、键名、原来写的值，按钮上的键还会写明是哪个按钮。
  包括：给 `size`、`close-on-click`、`custom-model-data` 加了引号，例如 `size: "54"`；`lore` 不是列表，或其中一行没有被 YAML 读成文字，
  例如没加引号的 `- &6Price: 100`；按钮的设置没有缩进写在名称下面。菜单照常加载，使用的默认值与以前相同。`size` 的警告还会写明哪些位置仍然有效（#91）。

## [4.0.1] - 2026-12-25

UltiMenu 4.0.1 requires UltiTools-API 7.8.0 or later. If you are upgrading from a version earlier than 3.0.0, first
read the [3.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.1/CHANGELOG.md#300---2026-12-07) and
[4.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.1/CHANGELOG.md#400---2026-12-24) sections of the
changelog, in that order. From 3.x, read only the 4.0.0 section.

UltiMenu 4.0.1 需要 UltiTools-API 7.8.0 或更高版本。从 3.0.0 以前的版本升级，请先依次阅读更新日志的
[3.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.1/CHANGELOG.md#300---2026-12-07) 和
[4.0.0](https://github.com/UltiKits/UltiMenu/blob/v4.0.1/CHANGELOG.md#400---2026-12-24) 两节；已经在用 3.x 的只需阅读 4.0.0 一节。

### Changed

- A button whose `price` is present but is not a plain number, such as `"500"`, `$500` or `1,000`, is now skipped
  with a warning that names the file, the button and the value. Such a button used to be free; after upgrading it
  no longer appears in the menu. Check the log and write the price without quotes, currency signs or thousands
  separators. `.nan` and `.inf` are skipped too. A button without a `price` is still free (#87).
- 按钮写了 `price` 但不是纯数字（例如 `"500"`、`$500` 或 `1,000`）时，现在会跳过该按钮，并在警告中写明文件、按钮和原值；
  以前这样的按钮会变成免费，升级后则不再显示在菜单里。请查看日志，把价格改成不带引号、货币符号和千分位逗号的数字。
  `.nan` 和 `.inf` 也会跳过。没写 `price` 的按钮仍然免费（#87）。
- Every button in the example menu now works on a new installation, without a second menu file, an economy, PlaceholderAPI
  or another module. The Server Rules button used to open a menu that did not exist, and the Spawn button ran a command
  that a new server does not have. An existing `menus/` folder is not touched (#84).
- 示例菜单里的每个按钮现在在新装的服务器上都能用，不需要第二个菜单文件、经济插件、PlaceholderAPI 或其他模块。以前「服务器规则」
  按钮会打开不存在的菜单，「主城」按钮执行的命令在新服务器上不存在。已有的 `menus/` 文件夹不会改动（#84）。
- When a button's command does not exist or its sender may not use it, the console now logs a warning that names the
  menu, the button, the player and the command. The server does not tell the module when a command runs but refuses
  its sender, such as a player-only command sent from the console, so that case logs no warning. No warning
  therefore does not mean that the command succeeded. The price is still charged and not refunded; whether it
  should be is still open in #85.
- 按钮的命令不存在或执行者无权使用时，控制台现在会记录警告，写明菜单、按钮、玩家和命令。命令已经执行、
  但自己拒绝执行者时（例如由控制台执行仅玩家可用的命令），服务器不会告诉模块，因此没有警告；没有警告不等于命令成功。
  仍然照常扣款且不退款；是否应当退款尚未决定，见 #85。

### Fixed

- With a regional console language such as `zh-CN`, `zh_CN` or `zh_TW`, the first start now creates the Chinese example
  menu instead of the English one (#83).
- 控制台语言为 `zh-CN`、`zh_CN`、`zh_TW` 等地区写法时，首次启动现在生成中文示例菜单，不再生成英文的（#83）。
- The warning for an invalid `position` now shows a quoted value with its quotes, and says that the number must be
  written without them (#86).
- `position` 无效时的警告现在会保留原值的引号，并说明数字不要加引号（#86）。

### Documentation

- The README now gives the `position` range as 0 to `size - 1` instead of 0-53 for every menu (#88), and says which
  language setting selects the example menu.
- README 中 `position` 的范围改为 0 到 `size - 1`，不再对所有菜单都写 0-53（#88），并写明示例菜单按哪项语言设置生成。

## [4.0.0] - 2026-12-24

### Changed

- The minimum framework version is now UltiTools-API 7.8.0 (3.0.0 required 7.1.0), and `plugin.yml`
  declares `api-version: 780`. An older framework refuses to load the module. Upgrade UltiTools to
  7.8.0 before replacing this module's JAR. Raising the minimum does not
  change menu files, configuration, commands or permissions.
- 最低框架版本提高到 UltiTools-API 7.8.0（3.0.0 要求 7.1.0），`plugin.yml` 声明 `api-version: 780`，更早的框架会拒绝加载本模块。
  更换模块 JAR 前请先将 UltiTools 升级到 7.8.0。提高最低版本本身不改动菜单文件、配置、命令和权限。
- A button whose `position` is not a whole number, such as `11.0` or `"11"`, is now skipped with a warning that
  names the file, the button and the valid range. 3.0.0 rounded the number down or used slot 0. Check the log
  after upgrading and write such positions as plain whole numbers.
- 按钮的 `position` 不是整数（例如 `11.0` 或 `"11"`）时，现在会跳过该按钮，并在警告中写明文件、按钮和有效范围。3.0.0 会
  舍去小数或改用 0 号格。升级后请查看日志，把这类位置改写成普通整数。

### Fixed

- When a paid button's command throws an error, the price is now refunded once and the player is told whether the
  refund succeeded. 3.0.0 kept the money. The remaining commands and the sub-menu are skipped; commands that
  already ran are not undone. A command that is unknown or only reports a failure is not refunded.
- 收费按钮的命令抛出异常时，现在会退款一次，并告诉玩家退款是否成功；3.0.0 不退款。其余命令和子菜单不再执行，已执行的
  命令不会撤销。命令不存在或只是提示失败时不退款。
- A paid click is no longer lost without a trace when the module unloads before the button's commands or the refund
  can run. If the money cannot be returned safely at that moment, the console logs
  `Manual refund required for <player> (<uuid>), menu <menu>, amount <price>. No deposit attempted.`
  Search the log for that line after a shutdown or after unloading the module, and pay those players back by hand.
  If no economy is available, the log says that the refund was not attempted.
- 模块在按钮命令或退款执行前卸载时，玩家付的钱不再无声丢失。当时无法安全退回的，控制台会记录
  `需手动退款给 <player>（<uuid>），菜单 <menu>，金额 <price>。尚未尝试入账。`
  关服或卸载模块后请在日志中查找这一行，并手动退款给这些玩家。没有可用的经济系统时，日志会写明未尝试退款。
- Paid buttons now work when the economy plugin cannot format an amount. 3.0.0 took the money and then ran nothing.
  The plain number, such as `15.0`, is shown instead.
- 经济插件无法格式化金额时，收费按钮现在能正常使用，并改为显示纯数字（例如 `15.0`）。3.0.0 会扣款但什么都不执行。
- A button whose `position` is outside the menu no longer stops the whole menu from opening. Only that button is
  skipped, with a warning.
- 按钮的 `position` 超出菜单大小时，不再导致整个菜单打不开；现在只跳过该按钮并记录警告。
- `click_cooldown_ms` is now measured between the server's events for two menu clicks, not between the ticks
  that run them. Waiting for a tick no longer makes a click just after the cooldown ignored, or one just before
  its end run and charge. A busy server can still fire a click's event late, which changes the measured time.
  The key, unit and default (200 ms) are unchanged (#77).
- `click_cooldown_ms` 现在按服务器触发两次菜单点击事件的时间间隔计算，不再按执行它们的 tick 计算。等待 tick 不再使
  冷却刚过时的点击被忽略，也不再使冷却将满时的点击执行并扣费。服务器繁忙时点击事件仍可能延后触发，影响算出的间隔。
  配置项名称、单位和默认值（200 毫秒）不变（#77）。
- The click cooldown now continues in a menu that a button opens, through `open-menu` or a command it runs such
  as `/menu shop`. A quick second click no longer buys something in the new menu. Menus a player opens with
  their own command or a bound item start without a cooldown, as before (#79).
- 点击按钮打开另一个菜单时（通过 `open-menu`，或按钮执行 `/menu shop` 之类的命令），点击冷却现在会延续到新菜单，
  手快多点的一下不再误买新菜单里的东西。玩家自己用命令或绑定物品打开的菜单仍从无冷却开始（#79）。

### Documentation

- The README no longer warns that a command added by `/menu reload` may need a restart. That applied to servers
  on which 3.0.0 and later do not load; the command is suggested and usable at once (#44).
- README 删除「通过 `/menu reload` 新增的命令可能要重启才可用」的说明：它只针对 3.0.0 起已无法加载本模块的服务端；
  现在新增后立即可补全、可使用（#44）。
- The README now says that `ultikits.menu.use` is granted to operators by default, so other players need it
  explicitly. The permission itself has not changed.
- README 现在写明 `ultikits.menu.use` 默认只给 OP，其他玩家需要单独授予。权限本身没有变化。

## [3.0.0] - 2026-12-07

### Changed in 3.0.0

- Requires UltiTools-API 7.1.0 or later, Paper 26.3 and Java 25. If using PlaceholderAPI, upgrade to 2.12.3 or later.
- Menus use framework-managed inventories. A second left click on the same button within 250 ms is suppressed; right clicks are not subject to this filter. Double-click events do not trigger buttons, and players can arrange their own inventory below the menu. Closing the menu before the queued button action starts discards the action: no charge and no commands. The shared menu cooldown is still 200 ms by default (50–5000 ms), and permission checks still precede any charge.
- Existing menu definitions and `&` colors remain supported. Bukkit material names are used for icons and bound items; unknown names and materials that are not items are reported separately.
- Bundled text uses per-recipient MiniMessage catalogues. To keep edits from old `lang/` files, use the [key mapping](docs/migration-6x-to-7x.md), copy them to `plugins/UltiTools/pluginConfig/UltiTools-Menu/messages/<locale>.yml`, and update formatting and named arguments. Old files are not imported.
- Back up before upgrading and restart after replacing the JAR. UltiMenu stores no item stacks of its own; any framework item data written by 7.x cannot be read by 6.x.

### Fixed

- A paid button that keeps the menu open no longer keeps the money when the player leaves before its
  commands run on the next tick: the commands are skipped, the price is deposited back, and the server
  log gets one warning (or, if the economy refuses the deposit, one warning saying so) (#50).
- 保持菜单打开的收费按钮：玩家在下一 tick 执行命令前离开时，不再只扣钱不执行；命令不执行，退还扣款，并在服务器日志
  记一条警告（经济系统拒绝入账时也记一条）（#50）。

### Added

- A menu may explicitly set `open-command: shop` to register `/shop` and `/ultimenu:shop`.
  Player-only, no arguments, same base and menu permissions as `/menu open <name>`.
  Bindings follow `/menu reload` (including file deletion/rename) and are removed on module uninstall.
  Duplicate requests are all refused; `/menu` is reserved; existing command owners and fallback
  labels are never overwritten. Warnings identify the files or existing owner. Invalid values
  disable only the binding. See README for accepted names and disabled values (#23).
- The old `command` key remains inactive and reports a warning; it now points operators to the
  explicit `open-command` opt-in. Existing menu files are never rewritten and copied legacy
  examples do not unexpectedly register a command. Shipped examples show only a commented opt-in.
- 菜单可通过新键 `open-command` 显式绑定独立命令；重载与卸载会清理，权限与普通打开路径相同。
  重名会拒绝并报告，不覆盖已有命令。旧 `command` 继续无效，已有配置不会自动改写（#23）。

## [2.0.0] - 2026-10-21

### Changed

- This version requires UltiTools 6.3.0 or later and declares `api-version: 630` in `plugin.yml`
  (the released 1.0.0 declared `620`). An older framework now refuses the module before its start-up runs, with a warning
  that the UltiTools version is outdated; the refusal names the module by its `plugin.yml` `name:`,
  `UltiTools-Menu`. The README states the framework minimum as UltiTools 6.3.0 or later
  (UltiKits/UltiTools-Reborn#544). Upgrade UltiTools to 6.3.0 before replacing this module's JAR.
- 本版本需要 UltiTools 6.3.0 或更高版本，并在 `plugin.yml` 中声明 `api-version: 630`（已发布的 1.0.0 声明的是 `620`）。更早的框架会在模块的启动逻辑
  运行之前拒绝加载它，并给出 UltiTools 版本过旧的警告；拒绝信息以 `plugin.yml` 的 `name:` 即 `UltiTools-Menu` 指代本模块。
  README 标明框架最低版本为 UltiTools 6.3.0 或更高版本（UltiKits/UltiTools-Reborn#544）。更换模块 JAR 前请先将 UltiTools 升级到 6.3.0。

- `plugin.yml` now declares `identify-string: ultimenu`, the key of this module's entry in the
  UltiCloud catalogue. The framework's update check and `/upm update` skip a module that does not
  declare it, so this module now takes part in both: a later published version carrying the same key
  is reported at startup and can be installed with `/upm update` (UltiKits/UltiTools-Reborn#474).
- `plugin.yml` 现在声明 `identify-string: ultimenu`，即本模块在 UltiCloud 模块目录中的条目键。框架的更新检查和
  `/upm update` 会跳过未声明该键的模块，因此本模块现在会参与两者：带有同一键的更高发布版本会在启动时提示，
  并可用 `/upm update` 安装（UltiKits/UltiTools-Reborn#474）。

- A menu button's `player-commands` now run on the next server tick, after the click and any menu
  close performed by the button, like its `console-commands` and `open-menu` already did. UltiTools 6.3.0 runs a
  module command's body at the moment it is dispatched, so a command run inside the click would have
  opened its menu inside the click event and the button's own close would then have shut it: a button
  whose command opens another module's menu (for example `player-commands: ["kits"]`) would have failed
  to open it or lost it straight away.
  The commands keep their order and their `{player}`/PlaceholderAPI replacement; the only difference
  is that the effects of the command now come one tick after the click (UltiKits/UltiMenu#28).
- 菜单按钮的 `player-commands` 现在在点击之后的下一个服务器 tick 执行；若按钮会关闭菜单，关闭也先于命令执行，与 `console-commands`、`open-menu`
  一致。UltiTools 6.3.0 在命令被分派的那一刻就运行模块命令的正文，在点击中执行会让命令在点击事件内打开菜单，随后按钮自己的关闭
  又会把它关掉，所以打开其他模块菜单的按钮（例如 `player-commands: ["kits"]`）原本会打开失败或被立刻关掉。命令的顺序与 `{player}`/PlaceholderAPI 替换不变，
  唯一区别是命令的效果比点击晚一个 tick（UltiKits/UltiMenu#28）。

- A player refused a menu because he lacks `ultikits.menu.use` is now told so by name: "You don't have
  permission to open this menu: you need ultikits.menu.use." A menu's own `permission` key still gives
  "You don't have permission to open this menu!". Both refusals used the second line, so neither the
  player nor an operator could tell which node to grant (UltiKits/UltiMenu#21).
- 因缺少 `ultikits.menu.use` 而被拒绝打开菜单的玩家，现在会看到点名该权限的提示：「你没有权限打开此菜单：需要
  ultikits.menu.use。」菜单自身的 `permission` 键仍给出「你没有权限打开此菜单！」。此前两种拒绝都用后者，玩家和运维都无法
  判断应授予哪个权限（UltiKits/UltiMenu#21）。

- The example menu copied into a new `menus/` folder at first start now follows the server's
  `language`: the jar ships `menus/en/example.yml` and `menus/zh/example.yml`, and a language without
  its own example gets the English one. It was English whatever `language` said. An existing `menus/`
  folder is never touched, so existing installs keep the menus they have (UltiKits/UltiMenu#26).
- 首次启动时复制到新建 `menus/` 目录的示例菜单现在跟随服务器的 `language`：jar 内附带 `menus/en/example.yml` 与
  `menus/zh/example.yml`，没有对应语言的示例时使用英文版。此前无论 `language` 为何都是英文。已有的 `menus/` 目录不会被改动，
  现有安装保留原有菜单（UltiKits/UltiMenu#26）。

- Language keys were renamed from Chinese sentences to ASCII keys (for example `menu.list.header`).
  If you customised this module's messages in your own language file -- a copy of an official file
  whose name starts with that file's language code and a hyphen (for example `lang/zh-myserver.json`),
  selected with `language: zh-myserver` in `plugins/UltiTools/config.yml` -- re-apply those edits to the new
  keys; until then each renamed message shows the text of the official language the name starts with. A copy
  whose name does not start with an official language code and a hyphen is still read, but every message
  it lacks then shows in English, with one warning. An edit made directly in an official
  language file (`lang/en.json`, `lang/zh.json`) is not kept: the framework restores the official files at
  every start and on every module reload and keeps the edited file as `.bak` (UltiKits/UltiTools-Reborn#616). A server that never
  customised messages needs no action.
- 语言键已从中文句子改为 ASCII 键（例如 `menu.list.header`）。如果你在自己的语言文件中自定义过本模块的消息——即把官方文件复制一份，文件名以该文件的语言代码加连字符开头
  （例如 `lang/zh-myserver.json`），并在 `plugins/UltiTools/config.yml` 中设置 `language: zh-myserver` 选择它——请把改动重新套到新键上；
  在此之前，改名的消息显示文件名开头那种官方语言的文本。文件名不以官方语言代码加连字符开头的副本仍会被读取，但其中缺少的消息
  都显示英文，并记录一条警告。
  直接在官方语言文件（`lang/en.json`、`lang/zh.json`）中做的修改不会保留：框架会在每次启动以及每次模块重载时恢复官方文件，并把修改过的文件
  保留为 `.bak`（UltiKits/UltiTools-Reborn#616）。从未自定义过消息的服务器无需任何操作。

### Removed

- The per-menu `command` key never took effect and has been removed; it can be deleted from existing
  menu files. A menu definition file could set a top-level `command` key, and the shipped
  `menus/example.yml` set `command: servermenu`, but no command was ever registered from it, so
  `/servermenu` never existed. Menus open exactly as before: `/menu <name>`, `/menu open <name>`, a
  matching bound item, or another menu's `open-menu` button. The shipped example no longer sets the
  key. Removing the setting is not a rejection of the feature: a menu's own slash command is
  requested as UltiKits/UltiMenu#23 (UltiKits/UltiMenu#12).
- A menu file that still sets `command` now logs one warning each time it is loaded — at every start
  and every `/menu reload` — naming the module, the file and the key. Removing a key from the code does
  not remove it from anybody's file, so without this an operator who had set it would see no trace of
  the removal. A server first started on an earlier version still has the old example's
  `command: servermenu` line in `menus/example.yml` and will see this warning for that file until the
  line is deleted (UltiKits/UltiMenu#12).
- 每个菜单的 `command` 键从未生效，现已移除；可从现有菜单文件中删除。菜单定义文件可以设置顶层 `command` 键，
  随附的 `menus/example.yml` 也设置了 `command: servermenu`，但本模块从未根据它注册任何命令，因此 `/servermenu`
  从未存在。打开菜单的方式与以前完全相同：`/menu <名称>`、`/menu open <名称>`、匹配的绑定物品，或另一个菜单按钮的
  `open-menu`。随附示例不再设置该键。移除该设置并不代表否决这项功能：为菜单单独绑定斜杠命令的需求已记录为
  UltiKits/UltiMenu#23（UltiKits/UltiMenu#12）。
- 仍设置 `command` 的菜单文件现在每次加载时（每次启动以及每次 `/menu reload`）都会输出一条警告，点名模块、文件与
  该键。从代码中移除一个键并不会把它从任何人的文件中移除，若没有这条警告，设置过该键的服主将看不到任何移除的痕迹。
  在更早版本上首次启动的服务器，其 `menus/example.yml` 中仍保留旧示例的 `command: servermenu` 一行，在删除该行
  之前会一直看到针对该文件的这条警告（UltiKits/UltiMenu#12）。

### Fixed

- `language: en` now applies to the `/menu` command description and to the refusal a console sender
  gets from `/menu <name>`, which showed a Chinese sentence in every language because neither had an
  English entry (UltiKits/UltiMenu#11); and to the five `/menu help` lines and the menu service's
  display name, which were fixed Chinese text. `language: zh` now also applies to the title a menu
  file without `title` gets (`Menu`) and to the console lines written while menu files load, which
  were fixed English text: an invalid menu size, a button with no item or an unknown material, a
  failed copy of the example menu, and the warning about a leftover `command` key. Their English wording is
  unchanged; under `language: zh` they are Chinese, except the file name, path and offending value,
  which are printed as written.
- `language: en` 现在对 `/menu` 命令描述、以及控制台执行 `/menu <name>` 时收到的拒绝提示生效（二者都没有英文条目，
  因此任何语言下都显示中文句子，UltiKits/UltiMenu#11）；也对 `/menu help` 的五行帮助与菜单服务的显示名称（原先写死为中文）生效。
  `language: zh` 现在也对未写 `title` 的菜单文件所得的默认标题（`Menu`）以及加载菜单文件时写出的控制台日志生效（原先写死为英文）：
  菜单大小无效、按钮未指定物品或物品材质无效、复制示例菜单失败，以及残留 `command` 键的警告。
  英文措辞不变；`language: zh` 下为中文，只有文件名、路径与出错的取值按原样打印。

- Uninstalling this module with `/upm uninstall UltiTools-Menu` now really removes its commands
  (`/menu`) and stops its bound-item listener from firing; this module has no unload work of its
  own. Previously this module's empty unload method replaced the framework's, so both stayed active
  until the server restarted (UltiKits/UltiMenu#16).
- 使用 `/upm uninstall UltiTools-Menu` 卸载本模块后，其命令（`/menu`）现在会被真正移除，其绑定物品监听器
  也不再触发；本模块自身没有卸载工作。此前本模块的空卸载方法替换了框架的卸载方法，因此两者都会一直生效到
  服务器重启（UltiKits/UltiMenu#16）。
- A button carrying both a `price` and an `open-menu` key no longer charges the player when the
  navigation is then refused. The sub-menu is now resolved and checked before the charge and before
  the button's player and console commands, so a button leading to a menu that does not exist — or
  that the player may not enter — costs nothing and runs nothing. Previously the charge, the
  `Deducted …` confirmation and the commands all happened first and the refusal came afterwards, with
  no refund, repeatable on every click (UltiKits/UltiMenu#20).
- 同时设置了 `price` 与 `open-menu` 的按钮，在导航被拒绝时不再扣费。子菜单现在会在扣费以及执行该按钮的玩家
  命令和控制台命令之前完成解析与权限校验，因此指向不存在或玩家无权进入的菜单的按钮既不扣费也不执行任何命令。
  此前扣费、“已扣除”提示和命令都会先发生，拒绝提示随后出现，且不退款，每次点击都会重复
  （UltiKits/UltiMenu#20）。

### Security

- Opening a menu now requires `ultikits.menu.use` on every path, and a menu's own `permission`
  key is honoured on every path. Two paths did not enforce this: a bound item opened a menu that
  set no `permission` key for any player holding a matching item, including one denied
  `ultikits.menu.use` (UltiKits/UltiMenu#14), and a button's `open-menu` key opened the menu it
  named with no check of any kind, so a menu's own `permission` key did not restrict who could
  reach it from a parent menu (UltiKits/UltiMenu#15). **Operators who relied on permission-free
  bound items must now grant `ultikits.menu.use` to the players who use them.** Until it is granted,
  a matching bound item is swallowed on right-click — it performs no ordinary use — and its holder is
  told he lacks permission every time, which is the form this arrives in as a support question. The
  node is not declared in `plugin.yml`, so it defaults to operators only.
- 现在每条打开菜单的路径都要求 `ultikits.menu.use`，并且每条路径都会检查菜单自身的 `permission` 键。此前
  有两条路径未作检查：绑定物品会为任何持有匹配物品的玩家打开未设置 `permission` 键的菜单，即使该玩家被明确
  拒绝了 `ultikits.menu.use`（UltiKits/UltiMenu#14）；按钮的 `open-menu` 键打开其所指菜单时不做任何检查，
  因此菜单自身的 `permission` 键无法限制谁能从父菜单进入（UltiKits/UltiMenu#15）。**此前依赖免权限绑定
  物品的服主，现在必须为使用这些物品的玩家授予 `ultikits.menu.use`。** 在授予之前，匹配的绑定物品右键会被
  拦截（不会产生其原本的使用效果），持有者每次右键都会收到无权限提示——这通常就是此问题被反馈时的表现。该
  权限节点未在 `plugin.yml` 中声明，因此默认只有管理员拥有。
