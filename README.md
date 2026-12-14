# BEMANI Charts

一款用 Kotlin 与 Jetpack Compose 编写的 Android 读谱工具，支持 Android 8.0 及以上。应用 ID 为 `com.harroyuz.bemanichartviewer`，可以和独立版 IIDX、DDR 同时安装。新包使用自己的数据目录，首次使用需要重新登录，旧应用的收藏、偏好和缓存不会自动迁入。

## 从选曲到练习

在曲库顶部切换游戏。首次打开各曲库需要联网。换游戏、查看成绩、打开谱面再返回时，会保留当前会话中的搜索和筛选。应用也会记住上次选择的游戏、演奏模式、收藏和播放配置。点击等级可直接打开相应谱面。IIDX 点曲名可看曲目详情；另外三款游戏点卡片会打开符合筛选条件的最高等级谱面。

| 游戏 | 数据与筛选 | 播放选项 |
| --- | --- | --- |
| IIDX | [Textage](https://textage.cc/score/)，SP / DP、版本、等级、曲目类型、灯、评级和地力表 | Hi-Speed、FHS 绿字、可视区域、固定流速、1P / 2P、MIRROR、RANDOM、DP FLIP、变速和变拍号 |
| DDR | [3icecream](https://3icecream.com/)，SP / DP、难度、整数等级、参考定数小数、版本和删除状态 | 4 / 8 轨、Real Speed、Speed Rate、Constant、Reverse、Mirror、DP Flip、Hold、Roll、Shock、STOP 和 DELAY |
| GTDR · GITADORA | [GDData 索引](https://gddata-mdb.selundine.top/mdb.json)，鼓 / 吉他 / 贝斯、难度、等级段、版本、长曲、在线音乐 | 鼓谱九轨与踏板突出、仅看踏板；吉他及贝斯五键和弦、空弦、长押、WAIL、左手与反向 |
| SDVX | [SDVX Chart Browser](https://sdvx.dev/)，难度、等级、版本、雷达最高项 | BT、FX、长押、双旋钮、直角和扩展轨迹，支持 M-Mod、反向、镜像、交换旋钮色和仅看旋钮 |

拖动进度条或上下拖动谱面可暂停并定位，左右跳转按钮按小节移动。点 **A–B** 记录起点，再点 **设 B** 确定终点并回到起点。播放时会反复练习这一段。点 **循环中** 或长按按钮取消。终点若比起点早或相距不足 0.4 秒，会重新设置起点。切换谱面后清空循环。

DDR 的 Constant 按音符距判定的实际时间控制淡入，可见时间可调到 100–3000 毫秒。滚动仍遵循谱内的 BPM 变化和停拍。等级的小数部分来自社区参考定数，缺失时仅显示整数。

## 在线音乐

在 GTDR 选择乐器，点 **筛选 → 有在线音乐**。例如搜索 `DAY DREAM`，选择鼓谱 MAS 9.99，点 **♫ 音乐**，缓冲完成后播放。

曲库以曲目 ID 和乐器标记可用音轨。应用读取同一来源的对应 Opus 音轨，根据 DTX 的 BGM 事件和节拍表确定起点。播放时由音频时钟驱动谱面，拖动、跳小节、A–B 循环都会同步。播放设置提供 ±1000 毫秒微调，正值让音乐晚响。切换谱面或退出播放器会释放音频，退到后台会暂停。

音频由用户主动开启，整首在内存中缓冲，单次上限 16 MiB。APK 不含音乐，应用不将音轨写入磁盘。曲库标记不保证远端文件始终可用。音源或解码失败时可继续静音读谱。其余游戏目前为静音播放。

## 账号和缓存

- **账号仅用于 IIDX**。在设置中登录 BJM 或 Firenet，可按来源查看成绩、历史、个人雷达和 Firenet 地力表。BJM 使用站点登录页，Firenet 会话使用 Android Keystore 加密。DDR 只用 BJM 的公开曲目表补充曲师，不读取 DDR 成绩。
- 曲库和音符分开加载。DDR、GTDR 和 SDVX 在进入曲库时检查本地快照，超过 24 小时会刷新，也可点右上角刷新按钮。新曲库校验成功才替换旧文件。三款游戏共用 120 MiB 的按需谱面缓存。已缓存的谱面过期后若联网失败会回退到旧谱面。设置中可清空四款游戏的谱面缓存。
- 数据完整性取决于第三方站点。SDVX 的曲目与难度有时先于音符数据上线。GTDR 只列出索引中有 DTX 的谱面。DDR 尚不支持 WARP、负 BPM 与负停拍。遇到缺失或不支持的数据，播放器会显示错误并允许切换难度。
- SDVX 展示按键、轨迹和时序，未模拟街机镜头和音效。GTDR 使用读谱轨道布局。各游戏的流速数值适合在本应用内调节，未做街机屏幕物理尺寸标定。

## 构建与验证

使用 JDK 17 和 Android SDK 36。用 Android Studio 打开 `android/`，或在 `android/local.properties` 以 `sdk.dir` 配置本机 SDK。

```sh
./gradlew -p android :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

默认从 `android/signing/signing.properties` 读取 `storeFile`、`storePassword`、`keyAlias` 和 `keyPassword`。如需复用独立版的证书，在本机 `android/local.properties` 设置 `bemani.signingRoot` 为原项目的 Android 工程根目录。签名配置和 `storeFile` 均相对该根目录解析。配置存在时两个构建变体使用同一证书，未配置时 Debug 使用本机调试签名，Release 未签名。请勿提交本机配置或密钥。

APK 输出目录为 `android/app/build/outputs/apk/`。离线数据核对任务与样本说明见 [验证记录](docs/verification.md)。

本项目基于 [IIDX Chart Viewer](https://github.com/HarroYuz/iidx-chart-viewer) 和 [DDR Chart Viewer](https://github.com/HarroYuz/ddr-chart-viewer) 的实现，沿用 [GPL-3.0](LICENSE)。第三方曲库、曲绘、谱面、音乐与商标的权利归各自权利人。请遵守来源站点的使用条款。
