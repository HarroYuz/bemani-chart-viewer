# BEMANI Charts

一款用 Kotlin 与 Jetpack Compose 编写的 Android 读谱工具，支持 Android 8.0 及以上。应用 ID 为 `com.harroyuz.bemanichartviewer`，可以和独立版 IIDX、DDR 同时安装。新包使用自己的数据目录，首次使用需要重新登录，旧应用的收藏、偏好和缓存不会自动迁入。

## 从选曲到练习

在顶部切换游戏时，底栏一起切换，设置始终在最右侧。首次打开各曲库需要联网。换游戏、查看成绩、打开谱面再返回时，会保留当前会话中的搜索和筛选。应用也会记住上次选择的游戏、演奏模式、收藏和播放配置。点击等级可直接打开相应谱面。IIDX 点曲名可看曲目详情。另外三款游戏点卡片会打开符合筛选条件的最高等级谱面。

| 游戏 | 数据与筛选 | 播放选项 |
| --- | --- | --- |
| IIDX | [Textage](https://textage.cc/score/)，SP / DP、版本、等级、曲目类型、灯、评级和地力表 | Hi-Speed、FHS 绿字、可视区域、固定流速、1P / 2P、MIRROR、RANDOM、DP FLIP、变速和变拍号 |
| DDR | [3icecream](https://3icecream.com/)，SP / DP、难度、整数等级、参考定数小数、版本和删除状态 | 4 / 8 轨、Real Speed、Speed Rate、Constant、Reverse、Mirror、DP Flip、Hold、Roll、Shock、STOP 和 DELAY |
| GTDR · GITADORA | [GDData 索引](https://gddata-mdb.selundine.top/mdb.json)，鼓 / 吉他 / 贝斯、难度、等级段、版本、长曲、在线音乐 | 鼓谱九轨与踏板突出、仅看踏板。吉他及贝斯五键和弦、空弦、长押、WAIL、左手与反向 |
| SDVX | [SDVX Chart Browser](https://sdvx.dev/)，难度、等级、版本、雷达最高项 | BT、FX、长押、双旋钮、直角和扩展轨迹，支持 M-Mod、反向、镜像、交换旋钮色和仅看旋钮 |

拖动进度条或上下拖动谱面可暂停并定位，左右跳转按钮按小节移动。

播放器采用统一的 IIDX 风格进度、BPM、NOTE 和 MEASURE 显示。顶部统计与播放控制和下方常驻音源行分开，音源名称可直接点选，开关音频不改变谱面区域高度。打开设置时使用当前谱面静音预览，关闭后返回原位置；播放或预览时保持屏幕常亮，暂停和退出时释放。非 IIDX 曲库的筛选由底部弹窗改为内联筛选面板，实时生效并支持分组重置。曲库卡片至播放器和设置开合复用 IIDX 的共享元素及展开动画，遵循关闭视觉效果设置。SDVX 的 NOTE* 包含旋钮谱面段计数，并非机台连击数。旋钮线的圆环为起点，菱形为终点，横向急转以箭头标明方向；实际谱面时序不变。

DDR 的 Constant 按音符距判定的实际时间控制淡入，可见时间可调到 100–3000 毫秒。DDR 滚动遵循谱内的 BPM 变化和停拍。GTDR 则按实际时间等速滚动，BPM 变化不加速或减速；显示的预计可见时间为应用内测算。 Real Speed 在实际变速且曲库提供当前 SP/DP 难度的有效主 BPM 时优先使用 [3icecream 曲库](https://3icecream.com/js/songdata.js)的主 BPM 作为参考（第三方数据，不代表官方推荐）；未提供则保留最大 BPM，恒定谱面使用实际 BPM。等级的小数部分来自社区参考定数，缺失时仅显示整数。

## 在线音乐

四款游戏均可配乐读谱。打开 **曲库 → 筛选 → 音乐**，用「有混音」找整曲候选，用「有录制」找 YouTube 玩家录制，用「已缓存」找本地已有音频的曲目。「缺整曲」列出没有完整混音候选的曲目，其中有些仍可播放分轨。「有原曲页」和「有 B 站页」分别筛选发行信息、作者投稿和 B 站相关视频。曲库标识只代表有匹配的条目。离线练习前，请先打开要练的难度并让音频加载完成。

进入谱面时，已缓存的音频默认开启，等你点播放才出声。同一首曲切换难度时优先沿用上次手选且已缓存的音源；单独绑定本谱面的本地录音仍独立保存。自动选择只读本地缓存，没有缓存时点 **♫** 启用音乐。点第二排左侧的音源名称或 **选择音源**，打开下列四个选项卡。

- **音频** 提供社区单曲、混音、合奏、单乐器或试听。可试 IIDX 的 `quasar`、DDR 的 `VOLAQUAS`、GTDR 编号 `0305` 的 `DAY DREAM` 和 SDVX 的 `PULSE LASER`。加载时可继续看谱或取消。自动选源优先复用已有混音，失败时尝试其他混音候选。点选具体条目可指定版本。
- **YouTube** 提供按难度排序的录制、站内搜索和分享链接输入。在独立视频校时窗口中保持官方播放器可见，竖屏使用紧凑视频小窗与下方谱面，横屏左右并排。暂停后拖动谱面对齐，再锁定联动预览、保存。可粘贴含 `?t=1m20s` 的链接跳过片头。需要联网，应用不提取或缓存 YouTube 音视频。若无法嵌入、断网或播放长时间没有进展，窗口会显示原因。可点「重试」「原站」或「换源」。
- **找歌** 按游戏和曲目 ID 显示发行页、作者投稿或玩家演示。点击后在原站打开。也可按曲名在 B 站、网易云音乐或网页中搜索，或导入自己的音频和录屏。外部页面不会自动联动、下载或计入「有混音」。
- **自选** 可从系统文件选择器导入有权使用的音频或录屏，也可粘贴 HTTPS 媒体直链或 [ZIv 单曲页](https://zenius-i-vanisher.com/v5.2/viewsimfile.php?simfileid=53166)。支持 MP3、Ogg、带 AAC 音轨的 MP4 等。本地录屏支持独立视频校时；缓存仅保留音轨，正常读谱不显示视频，原文件不变。远端视频需要支持分段读取，音视频交错排列时网络仍可能传输部分画面数据。临时链接过期或文件授权失效后需要重新选择。

**GTDR** 的整曲、三轨合奏和单乐器可通过换源手动试听。选择「绑定本谱面音频（本地）」可以把用户确认与当前乐器及难度匹配的音频或录屏绑定在该谱面上，独立保留校时及选择。GD Data 提供的鼓、吉他、贝斯是 Key 音。 三轨合奏采用较均衡的当前谱面乐器 50% 振幅，其余各 25%。分轨是整曲音源，不按难度拆分；保留单轨及原有独立 BGM 模式。手头有独立伴奏时，在音源页上方选择当前乐器或三轨，下方独立启用 **添加伴奏**，从已缓存候选或本地导入的独立伴奏中选择；组合仅使用已缓存分轨及本地/已缓存伴奏，按 DTX 起点合并，并保存伴奏偏移和选择。整曲混音仍作为独立音源。已含乐器的整曲直接播放，避免叠音。目前没有内置独立伴奏。重启应用后，已缓存的分轨仍需在本机重新解码合成。

**校时** 按游戏、曲目、音源分别保存，同一来源的各难度共用。点毫秒数打开 **本曲校时**，可精调、直接输入或恢复默认。正值让音乐晚响。部分社区音源设有实测起点，其他整曲在本机比对音乐起音和谱面音符，自选录屏可搜索最长 60 秒的片头。「建议微调」表示匹配不够确定。GTDR 和 SDVX 另有模式全局延迟。

APK 不含歌曲音视频。单份压缩音频上限为 16 MiB，需要转为 PCM 的混音和伴奏最长支持 180 秒。切换或退出谱面会释放播放器，退到后台暂停。网络、来源权限、地区和不同剪辑可能影响播放。加载失败仍可静音读谱。详见[音源清单与限制](docs/music.md)。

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

在 **成绩** 页登录或同步 BJM。DDR、GTDR、SDVX 也可选择 **导入文件**，支持 CSV、JSON 和 BJM 成绩 JSON，详见[格式与示例](docs/scores.md)。选择文件后先核对预览，再确认导入。点左上角的数据源可在 BJM 和文件间切换。BJM 复用站点网页登录，Firenet 会话使用 Android Keystore 加密。

BCV 统一管理四款游戏的 BJM 会话。若会话确实失效，可在设置或成绩页选择「验证登录」继续使用已有网页登录状态，不必先登出。临时网络或权限错误不会清除本地成绩；设置中的 BJM 登录诊断可复制脱敏的当前进程状态。显式登出才清除 BJM 登录凭据。

| 游戏 | 可用来源 | 底栏数据页 |
| --- | --- | --- |
| IIDX | BJM、Firenet | 成绩与历史、SP / DP 个人雷达 |
| DDR | BJM、文件 | 成绩、Flare Skill Best 90，SP / DP 分开 |
| GTDR | BJM、文件 | 成绩、Skill Best 50，DM / GF 分开 |
| SDVX | BJM、文件 | 成绩、VOLFORCE Best 50、个人与谱面雷达 |

- IIDX 保留原版的通关灯、BP、EX 分与评级差。DDR 的难度格显示 Flare、连击和评级字标。GTDR 显示达成率、等级与 FULL COMBO 或 EXCELLENT。SDVX 的成绩、雷达和曲库使用同一套评级与通关标记。
- DDR、GTDR 和 SDVX 曲库可按已玩、未玩、通关、未通关、全连、Best 筛选。点击已关联成绩可直接进入对应难度。文件和各 BJM 账号的成绩分开存储。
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

DDR 的 16 个评级字标与 10 个 Flare 徽章沿用 [DDR Chart Viewer 的移动端资源](https://github.com/HarroYuz/ddr-chart-viewer/tree/a73cb5a513bd08a5d131cd63a6394a8a66395cd4/android/app/src/main/res/drawable-nodpi)。字标源自 [DDR WORLD 社区主题](https://github.com/sameascopy/DDR-WORLD-THEME/tree/main/Graphics/ScreenSelectMusic)，徽章源自 [DDR A3 主题](https://github.com/broidmode/DDR-A3-THEME/tree/feature/A3-final/Graphics/MusicWheelItem%20Song%20NormalPart/flare)。相关图形权利归各自权利人。
