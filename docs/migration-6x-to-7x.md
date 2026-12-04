# UltiMenu: upgrading framework 6.x to 7.x

Copy custom values from your previous `lang/` files to `plugins/UltiTools/pluginConfig/UltiTools-Menu/messages/<locale>.yml`. Use MiniMessage styles and the named arguments from the bundled `messages/en.yml` or `messages/zh.yml`, not `%s` or `%d`. Do not edit `messages/reference/`. Run `/ul reload UltiTools-Menu` after changing an override.

| New key | Old Chinese text | Old English text |
| --- | --- | --- |
| `menu.service.name` | `自定义菜单功能` | `Custom Menu` |
| `menu.log.no_files` | `没有找到菜单配置文件` | `No menu configuration files found` |
| `menu.log.loaded` | `已加载菜单: %s` | `Menu loaded: %s` |
| `menu.log.load_failed` | `加载菜单失败: %s - %s` | `Failed to load menu: %s - %s` |
| `menu.log.loaded_count` | `共加载 %d 个菜单` | `Loaded %d menus` |
| `menu.error.not_found` | `菜单 '%s' 不存在！` | `Menu '%s' does not exist!` |
| `menu.error.no_permission_open` | `你没有权限打开此菜单！` | `You don't have permission to open this menu!` |
| `menu.error.no_permission_base` | `你没有权限打开此菜单：需要 %s。` | `You don't have permission to open this menu: you need %s.` |
| `menu.error.no_permission_button` | `你没有权限使用此按钮！` | `You don't have permission to use this button!` |
| `menu.error.no_permission_command` | `你没有权限执行此命令！` | `You don't have permission to execute this command!` |
| `menu.economy.unavailable` | `经济系统不可用！` | `Economy system is not available!` |
| `menu.economy.insufficient` | `余额不足！需要 %s` | `Insufficient balance! Requires %s` |
| `menu.economy.withdraw_failed` | `扣款失败！` | `Withdrawal failed!` |
| `menu.economy.charged` | `已扣除 %s` | `Deducted %s` |
| `menu.list.empty` | `没有可用的菜单` | `No menus available` |
| `menu.list.header` | `=== 可用菜单 ===` | `=== Available Menus ===` |
| `menu.reload.done` | `已重新加载 %d 个菜单` | `Reloaded %d menus` |
| `menu.command.description` | `菜单管理命令` | `Menu management command` |
| `menu.command.usage` | `用法：/%s` | `Usage: /%s` |
| `menu.log.invalid_open_command` | `UltiMenu: %s 中的 'open-command' 无效；请使用一个英文字母开头、后接最多 31 个英文字母、数字、下划线或连字符的名称（不含斜杠或命名空间）。已跳过命令绑定。` | `UltiMenu: invalid 'open-command' in %s; use a letter followed by up to 31 letters, digits, underscores or hyphens (no slash or namespace). Binding skipped.` |
| `menu.log.command_collision` | `UltiMenu: 拒绝注册 /%s（来自 %s）；该命令已被 %s 占用。已跳过命令绑定。` | `UltiMenu: refusing /%s from %s; command already claimed by %s. Binding skipped.` |
| `menu.error.player_only` | `只有玩家才能打开菜单！` | `Only players can open menus!` |
| `menu.help.header` | `=== UltiMenu 命令帮助 ===` | `=== UltiMenu Command Help ===` |
| `menu.help.quick_open` | `打开指定菜单` | `Open the named menu` |
| `menu.help.open` | `打开指定菜单（显式）` | `Open the named menu (explicit form)` |
| `menu.help.list` | `列出所有可用菜单` | `List all available menus` |
| `menu.help.reload` | `重新加载菜单配置（需要管理员权限）` | `Reload the menu configuration (requires admin permission)` |
| `menu.gui.default_title` | `菜单` | `Menu` |
| `menu.log.copy_example_failed` | `复制示例菜单失败: %s` | `Failed to copy example menu: %s` |
| `menu.log.invalid_size` | `菜单大小 %d 无效（%s），必须在 9-54 之间且为 9 的倍数` | `Invalid menu size %d in %s (must be 9-54 and multiple of 9)` |
| `menu.log.removed_command_key` | `UltiMenu: %2$s 中的 '%1$s' 已不再生效，可以从文件中删除——菜单通过 /menu <name>、/menu open <name>、绑定物品或其他菜单的 open-menu 按钮打开，本模块从未根据该键注册过任何命令；独立命令需要显式设置 'open-command'（UltiKits/UltiMenu#23，UltiKits/UltiMenu#12）。` | `UltiMenu: '%s' in %s no longer has any effect and can be deleted from the file -- a menu is opened with /menu <name>, /menu open <name>, a bound item or another menu's open-menu button, and no command was ever registered from this key; dedicated commands require explicitly setting 'open-command' (UltiKits/UltiMenu#23, UltiKits/UltiMenu#12).` |
| `menu.log.button_no_item` | `按钮 %s（%s）未指定物品，已跳过` | `Button %s in %s has no item specified, skipping` |
| `menu.log.button_invalid_material` | `按钮 %s（%s）的物品材质无效: %s，已跳过` | `Button %s in %s has invalid material: %s, skipping` |
| `menu.config.click_cooldown_ms` | `全局点击防抖毫秒数` | `Global click debounce in milliseconds` |

`menu.help.line` and `menu.list.entry` cover the formerly inline output layout. `menu.log.button_not_item`, `menu.log.bind_unknown_material`, and `menu.log.bind_not_item` are new diagnostics.
