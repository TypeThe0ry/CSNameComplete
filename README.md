# CrossServerNameComplete

CrossServerNameComplete is a Paper/Purpur backend plugin that improves command tab completion by querying the proxy-wide player list through the BungeeCord plugin messaging channel.

CrossServerNameComplete 是一个后端 Paper/Purpur 插件，用于通过 BungeeCord 插件消息通道获取全代理在线玩家列表，从而改进命令补全。

## Problem / 解决的问题

Many backend commands only know players on the current backend. In a proxy network, commands such as teleport or payment often need names from other backend servers. This plugin keeps a lightweight proxy-wide name cache and injects suggestions for selected commands.

很多后端命令只能识别当前后端的玩家。在代理网络中，传送、付款等命令经常需要补全其他后端的玩家名。本插件维护一个轻量的全代理玩家名缓存，并为指定命令注入补全建议。

## Platform / 平台

- Server: Paper/Purpur/Leaf backend
- API: Minecraft 1.21.x
- Folia-supported: true
- Channel: `BungeeCord`

## Completed Commands / 补全命令

| Command | Completed argument |
| --- | --- |
| `/tpa` | first argument |
| `/tpahere` | first argument |
| `/tphere` | first argument |
| `/tpignore` | first argument |
| `/tp` | first and second arguments |
| `/teleport` | first and second arguments |
| `/money` | first argument; second argument when subcommand is `pay` |

中文说明：

- `/tpa`、`/tpahere`、`/tphere`、`/tpignore`：补全第一个参数。
- `/tp`、`/teleport`：补全第一和第二个参数。
- `/money`：补全第一个参数；当第一个参数是 `pay` 时补全第二个参数。

## How It Works / 工作方式

- registers incoming and outgoing `BungeeCord` plugin messaging channels;
- requests `PlayerList` for `ALL` every few seconds while players are online;
- falls back to local backend names when proxy data is empty;
- listens to Paper's `AsyncTabCompleteEvent` and replaces completions only for supported command positions.

工作方式：

- 注册 `BungeeCord` 插件消息收发通道；
- 有玩家在线时定期请求 `ALL` 的 `PlayerList`；
- 代理数据为空时回退到本后端玩家名；
- 监听 Paper 的 `AsyncTabCompleteEvent`，只在支持的命令参数位置替换补全。

## Deployment / 部署

1. Install the jar on every backend where tab completion should work.
2. Restart the backend.
3. Join through Velocity/Bungee-compatible proxy messaging.
4. Test with `/tpa <tab>` or `/money pay <tab>` while players are on different backends.

中文步骤：

1. 将 jar 安装到需要跨服补全的每个后端。
2. 重启后端。
3. 通过 Velocity/Bungee 兼容代理进入服务器。
4. 在玩家分布于不同后端时测试 `/tpa <tab>` 或 `/money pay <tab>`。

## Verification / 验证

- Tab completion should include players from other backend servers.
- Suggestions should be case-insensitive and sorted.
- Unsupported commands should keep their normal completion behavior.

- 补全列表应包含其他后端玩家。
- 补全应不区分大小写并排序。
- 不支持的命令应保持原本补全行为。

## Troubleshooting / 排障

- If only local players appear, confirm proxy plugin messaging is enabled and at least one player is online to carry messages.
- If another plugin overrides completions later, check event priority and command-specific completion providers.
- If the proxy player list is empty, inspect proxy/backend channel compatibility.

- 如果只出现本服玩家，确认代理插件消息可用，并且有在线玩家可承载消息。
- 如果补全被其他插件覆盖，检查事件优先级和命令自己的补全提供器。
- 如果代理玩家列表为空，检查代理与后端的插件消息兼容性。
