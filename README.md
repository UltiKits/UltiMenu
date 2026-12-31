# UltiMenu

Requires UltiTools-API 7.15.0 or later.

[![UltiTools-API](https://img.shields.io/badge/UltiTools--API-7.15.0%2B-blue)](https://github.com/UltiKits/UltiTools-Reborn)

UltiMenu 是基于 UltiTools-API 框架开发的自定义菜单插件模块，允许服务器管理员通过 YAML 配置文件创建任意数量的 GUI 菜单，支持按钮命令、经济扣费、子菜单跳转、物品绑定和 PlaceholderAPI 变量。

## ✨ 功能特性

### 📋 菜单系统

在单个菜单文件里加 `style: modern` 即可按文件顺序自动排版、分区和分页。旧文件继续使用箱子。新安装可输入 `/menu quick` 试用。[查看格式、示例和材质包设置](docs/modern-menus.md)。**点击收费按钮立即扣款。**


- **多文件菜单** — 每个菜单一个 `.yml` 文件，放在 `menus/` 目录下
- **箱子大小** — 支持 9/18/27/36/45/54 格（1-6行）
- **颜色代码** — 标题和按钮名称支持 `&` 颜色代码
- **PlaceholderAPI** — 标题、按钮名称、Lore、命令均支持 PAPI 变量
- **权限控制** — 菜单和按钮均可设置独立权限
- **点击防抖** — 可配置的全局点击冷却（默认 200ms）

### 🔘 按钮功能

| 功能 | YAML 键 | 描述 |
|------|---------|------|
| 物品图标 | `item` | Material 名称（如 `DIAMOND_SWORD`） |
| 显示名称 | `name` | 支持颜色代码和 PAPI 变量 |
| 描述文本 | `lore` | 多行文本列表 |
| 箱子格子位置 | `position` | `0` 到 `size - 1` 的整数，不加引号（从左上角开始，27 格菜单为 0-26）；写错时跳过该按钮并记录警告 |
| 玩家命令 | `player-commands` | 以玩家身份执行的命令列表；只有一条时也可以直接写成一行文字。命令前不加 `/`，大小写要与实际命令一致；命令里有冒号加空格时，整条加引号。写成其他类型时跳过该按钮并记录警告 |
| 控制台命令 | `console-commands` | 以控制台身份执行的命令列表，写法同上 |
| 经济扣费 | `price` | 点击按钮扣除的金额（需 Vault 和经济插件）。写纯数字，不加引号、货币符号或千分位逗号；写错时跳过该按钮并记录警告。不写则免费。按钮有命令在服务器上不存在时，不扣款也不执行任何命令，玩家收到提示，控制台写明是哪条命令；命令存在但执行失败或无权使用时，照常扣款且不退款 |
| 子菜单 | `open-menu` | 点击后打开另一个菜单 |
| 点击关闭 | `close-on-click` | 点击后是否关闭菜单（默认 true） |
| 按钮权限 | `permission` | 使用此按钮所需的权限 |
| 模型数据 | `custom-model-data` | 自定义模型数据（资源包） |

### 📎 物品绑定

| YAML 键 | 描述 |
|---------|------|
| `bind-item` | 绑定的物品类型（如 `COMPASS`） |
| `bind-name` | 绑定的物品名称（可选） |
| `bind-lore` | 绑定的物品 Lore 关键词（可选） |

玩家右键点击匹配的物品时自动打开对应菜单。

### 🎮 命令

| 命令 | 描述 | 权限 |
|------|------|------|
| `/menu <名称>` | 打开指定菜单 | `ultikits.menu.use` |
| `/menu open <名称>` | 打开指定菜单（显式） | `ultikits.menu.use` |
| `/menu list` | 列出所有可用菜单 | `ultikits.menu.use` |
| `/menu reload` | 重新加载所有菜单配置 | `ultikits.menu.admin` |

执行 `/menu reload` 时玩家已经打开的菜单，重载后按钮不再执行：点击时不扣款、不执行命令，菜单会关闭并提示玩家重新打开。菜单文件没有改动也一样。

After `/menu reload`, a menu that a player already had open no longer runs its buttons, even if its file did not change.
A click charges nothing, closes the menu and asks the player to open it again.

## Dedicated menu commands / 独立菜单命令

Opt in separately for each menu by adding a top-level key to its definition file:

```yaml
# menus/shop.yml
open-command: shop
permission: server.shop
```

This registers `/shop` and `/ultimenu:shop` when menus load. The command opens that menu
for players only, takes no arguments, and requires **both** `ultikits.menu.use` and the menu's
`permission` when set. Console receives the player-only refusal; extra arguments print
`Usage: /<label>` without opening a menu. It supplies no argument completions.

- Names start with an ASCII letter and contain at most 32 ASCII letters, digits, `_` or `-`.
  Names are case-insensitive and stored in lowercase; omit the slash and namespace.
  Missing, null or empty means disabled. Invalid values warn with the file name and leave the
  menu available through the existing opening paths.
- `/menu reload` adds, changes and removes these commands and their suggestions immediately,
  including when a menu file is renamed, deleted or becomes invalid. Uninstalling the module removes its commands.
- `/menu` is reserved. If two files request the same command, **neither** binding is registered
  and a warning names both files. An existing command (including an alias or an occupied
  `ultimenu:<name>` fallback) is never overwritten; the warning identifies its owner and the
  requesting file. Choose another name and reload. The menu itself still loads.
- The old `command` key remains **inactive** and still warns on load. It is not an alias for
  `open-command`: old copied examples never silently activate `/servermenu`. To enable the new
  feature, explicitly add `open-command`; no existing menu file is rewritten automatically.
- The shipped example only comments out `open-command`; fresh installs do not claim a new
  global command by default.

每个菜单可显式添加 `open-command: shop` 启用 `/shop`；仍需基础权限与菜单权限，只允许玩家无参数调用。
重载会同步新增、修改和删除命令及其补全，卸载会清理命令。重名时拒绝绑定并报告文件或已有命令的所有者。
旧 `command` 键继续无效，不会因升级自动启用；现有配置不会被自动改写。

## 📦 安装

1. 使用 [UltiTools-API](https://github.com/UltiKits/UltiTools-Reborn) 7.15.0 或更高版本。本模块声明 `api-version: 71500`，更早的框架会拒绝加载它
2. 将 UltiMenu JAR 放入 `plugins/UltiTools/plugins/` 目录
3. 重启服务器（`/ul reload` 只重载配置，不会加载新的模块 JAR）
4. 首次启动会按控制台语言（框架的 `fallback-language`；它为 `auto` 时跟随 `language`；两项都是 `auto`，即新安装的默认值时，按服务器系统时区决定）生成箱子示例 `menus/example.yml` 和现代菜单示例 `menus/quick.yml`，支持中文（含 `zh-CN`、`zh_TW` 等地区写法）和英文，其他语言使用英文示例。示例里的按钮不需要其他插件或菜单文件。已有的 `menus/` 目录不会被改动
   - 按时区决定时，`Asia/Shanghai`、`Asia/Urumqi`、`Asia/Hong_Kong`、`Asia/Macau` 及其别名（如 `PRC`）使用中文，其他时区（包括许多云主机使用的 UTC）使用英文。想在这类主机上生成中文示例，请在首次启动前设置 `fallback-language: zh`
   - With both settings at `auto`, the default, the server's system time zone decides: `Asia/Shanghai`, `Asia/Urumqi`, `Asia/Hong_Kong`, `Asia/Macau` and their aliases (such as `PRC`) give the Chinese example, and any other zone, including UTC, gives the English one. Set `fallback-language` before the first start to choose

**或通过 UPM 安装:**
```
/upm install UltiMenu
```

## ⚙️ 配置文件

### 主配置 (`config/config.yml`)

```yaml
# 点击冷却时间（毫秒），防止快速连点
click_cooldown_ms: 200
```

### 菜单配置示例 (`menus/example.yml`)

```yaml
# 菜单标题，支持颜色代码和 PlaceholderAPI
# 箱子标题背景为浅灰色，请避免金色、黄色、白色和浅灰色文字。
title: "菜单 - {player}"

# 菜单大小（必须是9的倍数：9/18/27/36/45/54）
size: 27

# 打开菜单所需权限（可选）
permission: ""

# 物品绑定（可选）— 右键点击匹配物品打开菜单
bind-item: COMPASS
bind-name: "&6服务器菜单"

# 按钮定义
buttons:
  info:
    item: BOOK
    position: 11
    name: "&e&l服务器信息"
    lore:
      - "&7欢迎来到服务器！"
      - "&7当前在线: &a%server_online%"
    close-on-click: false

  spawn:
    item: ENDER_PEARL
    position: 13
    name: "&b&l回到出生点"
    player-commands:
      - "spawn"
    close-on-click: true

  vip-shop:
    item: GOLD_INGOT
    position: 15
    name: "&6&lVIP 商店"
    price: 100.0
    console-commands:
      - "give {player} diamond 1"
    lore:
      - "&7购买一颗钻石"
      - "&7价格: &e$100"
    permission: "server.vip"

  rules:
    item: PAPER
    position: 22
    name: "&c&l服务器规则"
    open-menu: "rules" # 需要先创建 menus/rules.yml
```

## 🔐 权限节点

| 权限 | 描述 | 默认 |
|------|------|------|
| `ultikits.menu.use` | 使用 /menu 命令打开菜单 | OP |
| `ultikits.menu.admin` | 使用 /menu reload 重载菜单 | OP |

非 OP 玩家需要显式授予基础权限 `ultikits.menu.use`。例如，`menus/shop.yml` 中的 `permission: ""` 只取消该菜单的额外权限要求，玩家使用 `/menu shop` 仍需基础权限。按钮也可单独设置权限。

Grant `ultikits.menu.use` explicitly to non-OP players. For example, setting `permission: ""` in
`menus/shop.yml` removes only the extra menu permission. Opening `/menu shop` still requires
`ultikits.menu.use`.

## 🔌 软依赖

| 插件 | 用途 |
|------|------|
| [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) | 在菜单标题、按钮名称、Lore、命令中使用变量 |
| [Vault](https://www.spigotmc.org/resources/vault.34315/) | 按钮经济扣费功能 |

## 🌍 多语言支持

模块自带简体中文和英文文案（`messages/zh.yml`、`messages/en.yml`）。框架设为 `language: auto` 时，菜单默认标题和聊天回复按玩家客户端语言显示，控制台和日志使用 `fallback-language`。服主自己写的标题、物品名和 Lore 不自动翻译。

### 从 UltiTools 6.x 升级

- 先备份 UltiTools 数据和配置，再替换 JAR 并重启。UltiMenu 不单独持久化物品；框架 7.x 写出的物品数据无法用 6.x 读取，回退时恢复升级前备份。
- 菜单 YAML 里的 `&` 颜色码仍有效。若安装 PlaceholderAPI，必须使用 **2.12.3 或更高版本**。
- 不会自动导入旧 `lang/` 自定义文案。按 [迁移对照表](docs/migration-6x-to-7x.md) 把改过的内容抄到 `plugins/UltiTools/pluginConfig/UltiTools-Menu/messages/<locale>.yml`，改用 MiniMessage 和命名参数，然后运行 `/ul reload UltiTools-Menu`。

## 📄 开源协议

本项目基于 [MIT License](LICENSE) 开源。

## 🤝 贡献

欢迎提交 Issue 和 Pull Request！

## 📞 支持

- GitHub Issues: [https://github.com/UltiKits/UltiTools-Reborn/issues](https://github.com/UltiKits/UltiTools-Reborn/issues)
- 文档: [https://doc.ultikits.com](https://doc.ultikits.com)
