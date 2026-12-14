# BEMANI Charts

一款用 Kotlin 与 Jetpack Compose 编写的 Android 读谱工具，支持 Android 8.0 及以上。应用 ID 为 `com.harroyuz.bemanichartviewer`，可以和独立版 IIDX、DDR 同时安装。新包使用自己的数据目录，首次使用需要重新登录，旧应用的收藏、偏好和缓存不会自动迁入。

## 从选曲到练习

在曲库顶部切换游戏。首次打开各曲库需要联网。换游戏、查看成绩、打开谱面再返回时，会保留当前会话中的搜索和筛选。应用也会记住上次选择的游戏、演奏模式、收藏和播放配置。点击等级可直接打开相应谱面。IIDX 点曲名可看曲目详情。另外三款游戏点卡片会打开符合筛选条件的最高等级谱面。

| 游戏 | 数据与筛选 | 播放选项 |
| --- | --- | --- |
| IIDX | [Textage](https://textage.cc/score/)，SP / DP、版本、等级、曲目类型、灯、评级和地力表 | Hi-Speed、FHS 绿字、可视区域、固定流速、1P / 2P、MIRROR、RANDOM、DP FLIP、变速和变拍号 |
| DDR | [3icecream](https://3icecream.com/)，SP / DP、难度、整数等级、参考定数小数、版本和删除状态 | 4 / 8 轨、Real Speed、Speed Rate、Constant、Reverse、Mirror、DP Flip、Hold、Roll、Shock、STOP 和 DELAY |
| GTDR · GITADORA | [GDData 索引](https://gddata-mdb.selundine.top/mdb.json)，鼓 / 吉他 / 贝斯、难度、等级段、版本、长曲、在线音乐 | 鼓谱九轨与踏板突出、仅看踏板。吉他及贝斯五键和弦、空弦、长押、WAIL、左手与反向 |
| SDVX | [SDVX Chart Browser](https://sdvx.dev/)，难度、等级、版本、雷达最高项 | BT、FX、长押、双旋钮、直角和扩展轨迹，支持 M-Mod、反向、镜像、交换旋钮色和仅看旋钮 |

拖动进度条或上下拖动谱面可暂停并定位，左右跳转按钮按小节移动。点 **A–B** 记录起点，再点 **设 B** 确定终点并回到起点。播放时会反复练习这一段。点 **循环中** 或长按按钮取消。终点若比起点早或相距不足 0.4 秒，会重新设置起点。切换谱面后清空循环。

DDR 的 Constant 按音符距判定的实际时间控制淡入，可见时间可调到 100–3000 毫秒。滚动仍遵循谱内的 BPM 变化和停拍。等级的小数部分来自社区参考定数，缺失时仅显示整数。

## 在线音乐

四款游戏都可以配乐读谱。打开 **曲库 → 筛选 → 音乐**，用「有混音」找整曲候选，用「已缓存」找已有本地音频的曲目。「有音源」或「有在线音乐」还包含三轨合奏、单乐器和官网试听。音频缓存与谱面缓存独立，离线练习前请先打开要练的难度。

1. 在 IIDX、DDR 或 SDVX 搜索 `Elemental Creation`，点难度进入播放器，然后点 **♫ 混音**。第一次需要联网。下载时可以先静音播放谱面，音频准备好会对齐到当前进度。点「取消」可终止加载。
2. 长按音符按钮或点 **换源**，可以选择其他可用音轨，或添加有权使用的 HTTPS 音频直链。没有内置音源的歌可点 **♫ 添加**。只支持能直接返回音频的地址，网页地址、登录页和播放列表均不适用。带签名的临时链接可能会失效。
3. **GTDR** 可用编号 `2105` 试整曲、三轨合奏和单乐器。GD Data 的鼓、吉他、贝斯是 Key 音。只有独立伴奏时才勾选 **独立 BGM，与 Key 音合奏**。应用会把伴奏按 DTX 起点与可用 Key 音合并，支持单独调整伴奏相对偏移。已经混入乐器的整曲独立播放，避免重复叠加。目前没有内置的独立伴奏直链。即使 Key 音已缓存，重启应用后仍需在本机将分轨解码合成。
4. 用 **− / +** 每次微调 25 ms，点中间的毫秒数打开 **本曲校时**，可精调、直接输入或恢复默认。正数让音乐晚响。起点和微调按游戏、曲目、音源分别保存，同一来源的不同难度共用。GTDR 和 SDVX 的播放设置另有模式全局延迟。

在线混音来自 [Smash Custom Music](https://smashcustommusic.net/game/1949) 的曲目播放器。应用只保存公开编号、时长与部分实测起点，其他曲目在本机提取音乐起音并与谱面音符时间比对。自动对齐会受前奏、剪辑和同名不同版本影响。「建议微调」表示匹配不够确定。三轨合奏来自 [GD Data](https://github.com/9DYnastY/GD-Data)，曲目 `VOLAQUAS` 还有 [BEMANI Fan Site](https://p.eagate.573.jp/game/bemani/fansite/p/music/) 的 10 秒试听，会自动定位到约 1 分 24 秒的片段。详见[音源清单与限制](docs/music.md)。

曲库标识表示已匹配到音源。站点可用性、网络速度和具体录音版本仍会影响播放。单文件传输上限 16 MiB，需转为 PCM 的混音和伴奏最长支持 180 秒，部分长曲只提供乐器分轨。APK 不含歌曲音频。音频由用户主动开启，切换或退出谱面释放播放器，退到后台暂停。没有音源或加载失败时可继续静音读谱。

## 缓存管理

打开 **设置 → 缓存管理** 查看占用、调整容量、按曲目清理音频、按游戏清理谱面或释放播放缓冲。清理缓存会保留曲库、收藏、成绩、音源链接和校时设置。自选链接存放在应用私有偏好设置中，避免在链接里携带长期凭据。

| 类别 | 规则 |
| --- | --- |
| 普通 BGM | 默认 1 GB（1024 MB），可输入 MB 数。超过上限时按最近使用时间淘汰，先移除最久未用的。设为 0 关闭普通 BGM 磁盘缓存。 |
| 收藏 BGM | 独立目录，无应用总量上限。任一关联曲目收藏即可保护共享录音。全部取消收藏后回到普通缓存并按上限清理。收藏本身不会主动下载歌曲。 |
| Key 音 | 按 GTDR 曲目和乐器保存，无应用总量上限。多游戏可共用同一组分轨。 |
| 谱面 | 四款游戏按需保存已打开的谱面，不设总量上限。IIDX 可顺带预读同曲其他难度。DDR 同曲的谱面共用一个文件。 |

BGM 按音源网址去重，在应用私有目录以 AES-GCM 加密缓存，数据密钥由 Android Keystore 保护。Key 音使用校验和检测文件损坏。存储空间不足或用户清理后，后续播放可能需要重新获取文件。卸载应用或清除应用数据会移除这些缓存。

## 账号和数据

- **账号仅用于 IIDX**。在设置中登录 BJM 或 Firenet，可按来源查看成绩、历史、个人雷达和 Firenet 地力表。BJM 使用站点登录页，Firenet 会话使用 Android Keystore 加密。DDR 只用 BJM 的公开曲目表补充曲师，不读取 DDR 成绩。
- 曲库和音符分开加载。DDR、GTDR 和 SDVX 在进入曲库时检查本地快照，超过 24 小时会刷新，也可点右上角刷新按钮。新曲库校验成功才替换旧文件。已缓存谱面优先从本地读取。需要更新谱面时可手动清理后重新打开。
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
