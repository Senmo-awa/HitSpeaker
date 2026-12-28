# 打到音响了 · Minecraft 1.21.11 分支

> 这是 **HitSpeaker 1.1.0** 的 Minecraft **1.21.11** 源码分支；26.x 多版本源码在 [`main`](https://github.com/Senmo-awa/HitSpeaker/tree/main)。

- modid：`hitspeaker`
- 目标：Minecraft 1.21.11 · Fabric Loader `>=0.20.1` · Fabric API `0.141.7+1.21.11` · Java 21+
- 仅客户端、仅适配烈阳之下（SunWorld）；其他服务器自动关闭。
- 功能与 main 的 26.x 版本一致：击杀播放音乐、多首 OGG 曲目随机选曲、武器过滤、`/hitspeaker`（别名 `/dadao`）指令、手动按键、开发版日志/采集、`priority` 配置（默认 0，与 AutoRainlove 的 1 联动）。
- 团队记功的重锤/长矛击杀需要最近 2 秒内用对应武器命中过消息中的受害者。
- 当前曲目播放期间，多次击杀不会重新选曲或从头播放；播放结束后下一次击杀才会再次触发。
- 发布包：`hitspeaker-1.1.0+mc1.21.11.jar`
  - [GitHub Release v1.1.0](https://github.com/Senmo-awa/HitSpeaker/releases/tag/v1.1.0)
- 详细功能、配置和指令说明见 [main 分支 README](https://github.com/Senmo-awa/HitSpeaker/blob/main/README.md)。

## 安装

1. 安装 Fabric Loader、Fabric API `0.141.7+1.21.11` 和 Java 21+。
2. 把 `hitspeaker-1.1.0+mc1.21.11.jar` 放进 `.minecraft/mods/`。
3. 启动后生成 `config/hitspeaker.jsonc` 与 `config/hitspeaker-state.json`。

## 构建

环境：JDK 21+（Loom 用 JDK 25 也可），Gradle Wrapper 9.9.4。

```powershell
.\gradlew.bat build                  # 开发版
.\gradlew.bat build -PdevBuild=false # 发布版
```

产物：`build/libs/hitspeaker-1.1.0+mc1.21.11-dev.jar` / `hitspeaker-1.1.0+mc1.21.11.jar`。

## 说明

- 1.21.11 与 26.x 使用不同的构建系统（本分支使用 remap Loom + 官方映射），源码功能相同。
- 自定义曲目只支持 OGG Vorbis；重锤/长矛团队记功击杀仍存在客户端无法完全区分的限制。
- 发布版不启用调试采集；开发版写入 `logs/hitspeaker/`。
- 内置《The Other Side of Paradise（DJ版）》音频仅用于演示，版权不适用 MIT 许可；代码以 MIT 开源。
