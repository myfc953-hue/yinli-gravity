# 引力 · Gravity

![引力开源项目横幅](docs/banner.png)

> 这个游戏由 DSH-GO 在安卓设备上制作。灵感来自六七年前玩过的一款游戏。

**一个离线、可玩的 Android 引力轨道小游戏。** 在摇杆上给行星一个初速度，让它飞进由多颗恒星组成的引力场，寻找能长期稳定运行的轨道。

> 这是个人独立开发的开源项目，与任何其他游戏、发行商或应用商店都没有关联，也未获得它们的认可。仓库不包含其他游戏的代码、素材、关卡、音乐或截图。

## 特性

- **冒险模式**：10 个关卡。点击地图放置行星，拖动左下角摇杆反向蓄力发射；全部行星连续稳定 5 秒过关。撞击恒星或飞出边界的行星会被回收并返还，没有失败。
- **拖尾与操作设置**：行星拖尾默认 4 秒，可在设置中用 0.5–10 秒滑块调整；创造模式的恒星拖尾共用同一滑块，且只在创造模式显示。设置页还提供摇杆灵敏度、功率曲线、死区、半径和反向弹弓调整。
- **无尽模式**：通关后继续游玩。回收行星会清空连续计时，同时记录最长连续稳定时间。
- **参考提示**：每关有一条绕恒星系统的长寿命参考轨道，并给出参考初速；轨道已按游戏实际物理验证约 600 秒。可在设置中切换“圆周轨道”或旧版“预览轨迹”。
- **无尽存档**：每关最多保存 5 份当前行星状态（位置、速度、手牌与计时等），最长连续稳定的一份优先保留。选择关卡后，可以从二级菜单读取任意一份存档或重新开始。
- **关卡编辑器**：整屏画布、网格吸附、放置恒星与行星、直接输入半径、撤销/重做、试玩，以及用特征码分享。
- **创造模式**：给恒星和行星设置初速度后运行，支持调整时间流速（0.25×–10×）和恒星互引。
- **外观与本地数据**：浅色/深色主题、引力场线条、自定义恒星/行星贴图；进度、作品和贴图保存在本机。
- **语言**：设置里可在中文和 English 之间切换，立即生效；内置关卡名和提示文案同步翻译，自定义关卡、场景名称保持原样。
- **离线**：不申请网络、存储或振动权限，无广告、无内购。

## 下载与运行

安装包发布在 [GitHub Releases](../../releases/latest)。需要 Android 7.0 或更高版本。

## 本地构建

环境要求：JDK 17、Android SDK Platform 34（Android Studio 或命令行均可）。

```bash
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug
```

仓库不包含发布签名密钥，默认的 `assembleRelease` 会生成未签名包。维护者可在本机的 `~/.gradle/gradle.properties` 配置：

```properties
yinli.releaseStoreFile=/absolute/path/to/release.jks
yinli.releaseStorePassword=...
yinli.releaseKeyAlias=...
yinli.releaseKeyPassword=...
```

不要提交密钥文件或密码。

## 操作

- 点击地图放置行星；拖动摇杆蓄力，松手发射。
- 双指缩放和平移地图。
- 摇杆蓄力时，顶部 HUD 会显示当前初速。
- 在提示确认框中查看参考轨道；提示不会自动发射行星，也不会改变进度。

## 素材与依赖

- 画面由应用内绘制；图标为项目内矢量资源。
- 背景音乐与音效由 [`scripts/generate_audio.py`](scripts/generate_audio.py) 本地合成。
- 运行时使用 Kotlin、Jetpack Compose、AndroidX 等开源组件，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 许可

本项目代码与自制素材采用 [MIT License](LICENSE)。第三方组件保留各自许可证。

## 反馈

欢迎通过 Issues 报告问题或提交改进。请不要在 Issue 中放入签名密钥、真实姓名住址等隐私信息；也不要上传其他游戏的素材或截图。

## English summary

Gravity is an offline Android gravity puzzle game built with Kotlin and Jetpack Compose. Launch planets with a joystick, let them orbit multiple stars, and keep the system stable. It includes 10 adventure levels, an endless mode with saved runs, a level editor, custom textures, and optional short preview hints. The interface can be switched between Chinese and English in Settings. The project is independent and is not affiliated with or endorsed by any other game. Source and assets in this repository are the project's own; third-party libraries are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Licensed under MIT.
