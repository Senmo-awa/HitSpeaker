# 打到音响了 · HitSpeaker

> Minecraft **1.21.11 / 26.1–26.4.1** · Fabric · 纯客户端模组  
> **目前仅适配 `mcbi.top`（SunWorld）服务器**。在其他服务器会自动关闭。

- 中文显示名：**打到音响了**
- modid：`hitspeaker`
- 当前版本：`1.1.0`（1.21.11 + 26.x 多版本；jar 文件名带 `+mc1.21.11` / `+mc26.1` 等后缀）
- 仅客户端生效，不向服务器发送数据包或聊天。

---

## 功能

- 玩家击杀玩家后播放一首音乐（默认播放内置的《The Other Side of Paradise（DJ版）》）。
- 曲目在配置文件中配置，可以替换为其他 OGG，也可以添加多首曲目；每次击杀随机选择一首。
- 可选的武器过滤：默认关闭（任意击杀都播放）；开启后默认只认“重锤”。
- 与 [残局自动播放雨爱 / AutoRainlove](https://github.com/Senmo-awa/AutoRainlove) 共享音乐优先级：本模组默认 `0`，对方默认 `1`。
- 其他服务器自动关闭，按键可临时强制启用。
- `/hitspeaker on|off`（别名 `/dadao`）全局开关；按键手动开关音乐。
- 开发版提供调试日志与数据采集；发布版不采集。

## 安装

1. 安装 Fabric Loader（`>= 0.20.1`）、与你游戏版本对应的 Fabric API；26.x 需要 Java 25+，1.21.11 需要 Java 21+。
2. 按游戏版本选择对应的 jar 放进 `.minecraft/mods/`（见下表）。
3. 启动后生成：
   - `config/hitspeaker.jsonc`：主要配置（带中文注释）
   - `config/hitspeaker-state.json`：全局开关与手动音乐开关
4. 在“控制 → 按键绑定 → 打到音响了”里给“手动开关打到音响了 / 非适配服务器强制启用”设置按键。

## 多版本

| 目标版本 | 实际支持 | jar | 编译用 Fabric API |
|---|---|---|---|
| `1.21.11` | 1.21.11 | `hitspeaker-1.1.0+mc1.21.11.jar` | 0.141.7+1.21.11（Java 21+） |
| `26.1` | 26.1 / 26.1.1 / 26.1.2 | `hitspeaker-1.1.0+mc26.1.jar` | 0.145.4+26.1.1（编译基准 26.1.1） |
| `26.2` | 26.2 | `hitspeaker-1.1.0+mc26.2.jar` | 0.161.2+26.2 |
| `26.3` | 26.3 | `hitspeaker-1.1.0+mc26.3.jar` | 0.170.0+26.3 |
| `26.4` | 26.4 / 26.4.1 | `hitspeaker-1.1.0+mc26.4.jar` | 0.169.4+26.4（编译基准 26.4.0） |

每个 jar 的 `fabric.mod.json` 使用对应的 `~1.21.11` / `~26.1` / `~26.2` / `~26.3` / `~26.4` 依赖范围。Fabric API 请安装与你的游戏版本匹配的版本。1.21.11 的源码在 [`mc-1.21.11`](https://github.com/Senmo-awa/HitSpeaker/tree/mc-1.21.11) 分支。

## 指令

主指令为 `/hitspeaker`，同时注册了更短的别名 `/dadao`，两者功能完全相同。

| 指令 | 作用 |
|---|---|
| `/hitspeaker` 或 `/hitspeaker status` | 查看开关、适配状态、优先级、曲目、武器过滤、日志位置 |
| `/hitspeaker on` | 开启全局功能（不会绕过服务器适配限制） |
| `/hitspeaker off` | 关闭全局功能并停止当前音乐 |
| `/hitspeaker reload` | 重载配置、曲目列表、自定义曲目资源包和武器过滤 |
| `/hitspeaker dump` | 导出当前调试快照（仅开发版） |
| `/hitspeaker debug` / `debug on|off` | 查看/切换开发调试采集（仅开发版） |

`/dadao` 支持相同子指令。

### 按键

- 目标服务器：切换“音乐手动开关”，关闭后不会因击杀播放。
- 非适配服务器：按一次临时强制启用，再按一次恢复自动关闭；换服/重连后自动失效。
- 全局 `/hitspeaker on|off` 是总闸，不会绕过服务器适配限制。

## 曲目配置

配置项 `tracks`：

```jsonc
"tracks": [
  "builtin",
  "D:/Music/歌1.ogg",
  "D:/Music/歌2.ogg"
]
```

- `"builtin"`：使用内置默认曲（《The Other Side of Paradise（DJ版）》）。
- 其他字符串：OGG Vorbis（`.ogg`）绝对路径，可添加任意多首。
- 每次击杀从当前可用曲目中**随机选一首**播放一次；连续两次不会优先重复同一首（只有一首时除外）。
- 无效、缺失或非 OGG 文件会被跳过；全部无效时回退到内置曲。
- 自定义曲目会被复制到 `resourcepacks/hitspeaker_custom/` 并自动启用资源包；首次设置或更换文件会自动重载一次资源包。

## 武器过滤

配置项：

```jsonc
"weaponFilterEnabled": false,
"allowedWeapons": ["重锤"]
```

- `weaponFilterEnabled=false`（默认）：任何被系统消息确认的自己的击杀都会播放。
- `weaponFilterEnabled=true`：只允许 `allowedWeapons` 中配置的武器/方式。
- 开启后默认只认 `重锤`。推荐中文名：`重锤`、`锤`、`矛`、`长矛`、`弓`、`剑`、`斧`、`三叉戟`、`虚空`、`悬崖`、`断线`。
- 也可以写物品 ID，例如：
  - `minecraft:mace`、`minecraft:trident`、`minecraft:bow`、`minecraft:crossbow`
  - `minecraft:iron_sword`、`minecraft:diamond_sword`、`minecraft:netherite_axe`
- 使用物品 ID 时，会结合击杀瞬间主手（最近约 1 秒）持有的物品判断；中文武器名也会匹配物品显示名或已知类别。

### 服务器消息识别与限制

本模组从服务器系统消息识别击杀：

- 自己名字记功：`xxx被Senmo_awa击杀。`、`xxx被Senmo_awa丢进了虚空。`、`xxx被Senmo_awa推下了悬崖。`
- 战斗中断线：`xxx在与Senmo_awa战斗时断开连接。`
- **团队记功**：本服务器用重锤/长矛击杀时，消息可能只显示队伍，例如 `xxx被红队的重锤粉碎了！`，不显示玩家名。  
  这类消息还要求：你在场、你的队伍标签匹配，并且**最近 2 秒内用对应武器命中过消息里的受害者**（客户端攻击事件记录，目标名必须与消息中的受害者一致），才会当作你的击杀。只有手持武器不会再触发；但如果队友击杀了你 2 秒内刚命中过的同一个目标，客户端仍然无法完全区分。

## 音乐优先级

与 [残局自动播放雨爱](https://github.com/Senmo-awa/AutoRainlove) 通过 Fabric Loader ObjectShare 共享当前播放优先级：

- HitSpeaker 默认 `priority = 0`；AutoRainlove 默认 `priority = 1`。
- 当另一个模组正在以**同级或更高优先级**播放时，本模组的击杀不会触发。
- 更高优先级触发时会接管正在播放的低优先级音乐；低优先级会让位。
- 未安装另一个模组时，优先级检查无影响。
- 修改 `priority` 后 `/hitspeaker reload` 生效。

## 服务器适配

默认只在 `mcbi.top`（含子域名）或服务端 brand 为 `SunWorld` 时工作；其他服务器自动关闭。手动按键可临时强制启用（换服/重连失效）。本模组不限定游戏模式，但击杀识别规则是按 `mcbi.top` 的 BedWars1058 消息实践过的。

配置项：

```jsonc
"targetServerHosts": ["mcbi.top"],
"targetServerBrands": ["SunWorld"]
```

## 调试与日志（开发版）

- 开发版日志目录：`logs/hitspeaker/session-*.log` 与 `session-*.jsonl`。
- 记录聊天/系统消息、识别到的击杀、武器过滤结果、优先级拦截、曲目选择、资源包重载、适配策略切换。
- 快照包含服务器、玩家、主手物品、队伍标签、曲目列表、优先级等；`/hitspeaker dump` 可手动导出。
- 自动关闭状态下不自动采集（手动 dump 除外）。
- 发布版（`-PdevBuild=false`）不启用采集、不创建调试日志。
- 日志可能含聊天和服务器地址，请勿公开上传。

## 构建

环境：JDK 25，Gradle Wrapper 9.9.4。

```powershell
# 26.4.x（默认，编译基准 26.4.0）
.\gradlew.bat build -PdevBuild=false

# 其他 26.x 版本线
.\gradlew.bat build -PdevBuild=false -Pminecraft_version=26.1.1 -Pfabric_api_version=0.145.4+26.1.1 -Pmc_target=26.1
.\gradlew.bat build -PdevBuild=false -Pminecraft_version=26.2 -Pfabric_api_version=0.161.2+26.2 -Pmc_target=26.2
.\gradlew.bat build -PdevBuild=false -Pminecraft_version=26.3 -Pfabric_api_version=0.170.0+26.3 -Pmc_target=26.3
```

去掉 `-PdevBuild=false` 即构建对应版本线的开发版。产物：`build/libs/hitspeaker-1.1.0+mc<版本>[-dev].jar`。

1.21.11 版本使用分支中的构建系统：

```powershell
git switch mc-1.21.11
.\gradlew.bat build -PdevBuild=false   # 产物 hitspeaker-1.1.0+mc1.21.11.jar
```

## 已知限制

- 当前多版本覆盖 Fabric 的 Minecraft 1.21.11 与 26.1–26.4.1 稳定版；只适配 `mcbi.top`。
- 团队记功的重锤/长矛击杀增加了“2 秒内用对应武器命中过受害者”的判断，但仍无法 100% 确认击杀者（见上文）。
- 曲目只支持 OGG Vorbis。
- 击杀后每次都会重新随机选曲并从头播放；如果短时间内连续击杀，会重新开始。
- 内置《The Other Side of Paradise（DJ版）》音频仅用于本项目演示，版权不适用 MIT 许可。

## 许可

代码以 [MIT](LICENSE) 协议开源。内置音频文件不在 MIT 许可范围内。
