# SkyADB(CutePZY fork)

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="SkyADB(CutePZY fork)" width="200">
</p>

SkyADB(CutePZY fork) 是一款运行在 Android 手机上的 ADB 调试与设备管理工具。本项目 fork 自 [CN-QiuWan/SkyADB-Pro](https://github.com/CN-QiuWan/SkyADB-Pro)（上游为 [sky22333/skyadb](https://github.com/sky22333/skyadb)），遵循 GPL-3.0 协议。支持无线 ADB、无线调试配对、扫码连接、局域网发现、USB OTG，以及屏幕镜像、应用管理、文件管理、Shell、ADB Shell、系统状态与 AI 助手（OpenAI 兼容接口、MCP、设备操作工具）等能力。提供 Material3（默认）与 Miuix 两套界面，可在「设置 → 界面风格」中切换。

可在「设置 → ADB / Fastboot 实现」中在两种实现间切换：内置 kadb + 自研 Fastboot，或随安装包内嵌的原版 `adb` / `fastboot`（来源为 Termux `android-tools` 37.0.1 / AOSP platform-tools，构建时下载并校验，不提交二进制；原版模式仅支持单设备，并通过应用内 `UsbManager` 传递 USB fd）。原版模式还提供 ADB Server 端口（默认 5037）与设备页顶部状态栏（启动 / 终止 / 重新启动）。

- **用户文档 / User guide**：[简体中文](docs/guide.md) · [繁體中文](docs/guide-zh-TW.md) · [English](docs/guide-en.md)（应用内「设置 → 用户文档」按应用语言在线查看对应版本）
- **下载**：[Releases](https://github.com/ThePZY3473/SkyADB/releases/latest)，同时提供通用包 `SkyADB-<版本>-<渠道>.apk` 与按 ABI 精简的 `-arm64-v8a` / `-armeabi-v7a` / `-x86_64` / `-x86` 安装包及各自 `.sha256` 校验文件
- **构建**：`./gradlew assembleRelease`（通用包）或 `./gradlew assembleRelease -PskyAbi=arm64-v8a`（单 ABI）；需 JDK 21、Android SDK、Python 3、patchelf、CMake 3.22.1 与 NDK 27.2.12479018
- **联系**：CutePZY@qq.com
- **原仓库**：[CN-QiuWan/SkyADB-Pro](https://github.com/CN-QiuWan/SkyADB-Pro) · [sky22333/skyadb](https://github.com/sky22333/skyadb)

完整功能说明、使用教程、ADB Shell 命令参考、镜像站配置与常见问题请阅读 [简体中文文档](docs/guide.md)、[繁體中文文件](docs/guide-zh-TW.md) 或 [English guide](docs/guide-en.md)。
