# 0.3.0 验证记录

2026-12-14 在两台 Android 36.1 模拟器上抽查。未使用真实成绩账号，未实测手机扬声器或蓝牙耳机的输出延迟。

## 构建与附件

- Debug、Android 测试包和 R8 Release 均成功。249 项 JVM 测试和 5 项 Android 设备测试通过。Lint 有 0 个错误、38 个警告、8 个提示。曲库核对和原有 386 份谱面来源核对通过。复查命令见下方 0.2.0 记录。
- 应用 ID 为 `com.harroyuz.bemanichartviewer`，versionCode 为 3，最低 API 26。Release 与 0.2.0 证书 SHA-256 同为 `67bfbd21be50fe1846837eaf7f3f35390dac252df9a7d6d31b9cd9eaf766e67f`，证书名称为 Android Debug。
- APK 为 2,629,687 字节，SHA-256 为 `3e2fd8713cbeb4d64e09a1caebeabb3163f2c492c6ca6d8d2987da5104eeab3d`。从 GitHub 草稿取回的 APK 和本地构建逐字节一致，重新验签通过。检查文件名和媒体文件头未发现歌曲、视频或私钥。包内四份 TSV 与源文件逐字节一致，共 3,918 个游戏曲目匹配到社区音频，1,253 个游戏曲目匹配到录制，详见[音源清单](music.md)。这些数量仅代表索引匹配。

## 播放与缓存抽查

| 场景 | 结果 |
| --- | --- |
| 多游戏复用 | GTDR 与 IIDX 的 DAY DREAM 共用一份 1,800,150 字节的加密音频，起点分别为 −332 和 +2668 ms。DDR 和 SDVX 的 VOLAQUAS 共用一份 3,389,968 字节的音频。两个游戏组均实测过在另一款游戏断网复用。 |
| 纯音轨 | IIDX quasar 的单曲包只保存加密后的 MP3，共 2,660,372 字节，本机测得起点 −3860 ms，独立测算 −3856 ms。SDVX PULSE LASER 也能从单曲包成功播放。SDVX Timepiece phase II 从有视频附件的单曲页直接读取 Ogg。 |
| 录屏 | 通过系统文件选择器导入 585,443 字节的自制 H.264 和 AAC 测试视频。缓存只有 187,085 字节的加密音频，未见临时视频。设备测试另用内存构造的双轨文件核对单音轨与定位，用模拟 HTTP 206 响应核对前后跳读。 |
| YouTube | 测试网络与 YouTube 的 TLS 握手失败。实测错误提示和切回本地音源。用无网络的 WebView 测试替身验证播放、暂停、跳转、切后台和嵌入错误处理。尚未验证在线 iframe 实播。 |
| 离线覆盖安装 | 两台模拟器关闭 Wi-Fi 和移动数据，确认无默认网络，覆盖安装签名 Release。GTDR DAY DREAM MAS、IIDX DAY DREAM SPA、SDVX VOLAQUAS EXH 和 DDR VOLAQUAS EXP 均恢复已存音频和谱面，系统播放器均进入播放状态。DDR 上次保存的 12 ms 起点优先于新版 16 ms 预设。 |

---

# 0.2.0 验证记录

2026-12-14 在两台 Android 36.1 模拟器上分开测试联网与离线场景。以下是抽样验证。没有用真实 BJM 或 Firenet 账号同步，也没有用实体设备扬声器或蓝牙耳机测出音延迟。

## 安装包与测试

- Debug、Android 测试包及启用 R8 的 Release 均构建成功。238 项 JVM 单元测试通过，失败、错误及跳过均为 0。覆盖解析、延迟换算、缓存损坏、LRU、跨游戏复用、收藏转移与按需清理。Android Lint 报告有 0 个错误、38 个警告和 8 个提示。
- 1 项 Android 设备测试通过。在模拟器上生成三轨 48 kHz Opus 和 44.1 kHz WAV 伴奏，从加密缓存重读后混音。用 725 ms 的谱面起点和 500 ms 的伴奏偏移，检查伴奏开始前、播放中、结束后两声道能量。该测试不依赖远端站点或歌曲文件。
- Release 包名为 `com.harroyuz.bemanichartviewer`，versionCode 为 2，最低 API 26。检查压缩包中的文件名和音频文件头，未发现歌曲或签名私钥。签名证书 SHA-256 与 0.1.0、独立版 IIDX 和 DDR 一致，证书名称为 Android Debug。
- APK 共 2,479,604 字节，SHA-256 为 `4901473e31713e0d4c4db90ab46dea387cbf7d5989877360a9ad304e0f21ccf9`。从 GitHub 草稿取回 APK 后，逐字节比对与签名验证都通过。在另一个干净的模拟器中先安装 0.1.0，再用取回的附件执行覆盖安装。系统记录的应用 UID 和首次安装时间未变，版本号从 1 升至 2。

## 音源与缓存

| 场景 | 检查结果 |
| --- | --- |
| Elemental Creation | IIDX、DDR、SDVX 共用同一份约 5.9 MB 的混音文件。前两款的预设起点为 408 ms，SDVX 为 972 ms。分别打开各游戏的谱面后断网重试，核对了跨游戏复用。 |
| 收藏与取消收藏 | 收藏关联曲目后，已下载的歌曲转入收藏目录。全部取消收藏时回到普通目录。更改普通上限和按曲目清理 Key 音均不删除谱面。 |
| 覆盖安装与断网 | 用签名 Release 覆盖测试版，关闭模拟器 Wi-Fi 和移动数据。SDVX EXH 17 保留了 +50 ms 微调，实际起点显示 1022 ms。DDR VOLAQUAS EXP 保留 10 秒片段，自动定位至约 1 分 24 秒。两台模拟器的 MediaPlayer 均进入播放状态。 |
| GTDR 2105 | 分别检查公开整曲混音和鼓、吉他、贝斯合奏。三轨 Key 音共约 3.1 MB。签名 Release 断网冷启动后可以复用，保留 +25 ms 调整。模拟器重建三轨合奏时，本地解码需要数十秒。三轨本身没有独立 BGM。外加独立伴奏的同步由合成测试信号验证。 |
| 慢速网络 | 在测试网络下，部分整曲首次加载耗时约 4 至 8 分钟。下载期间可取消或先静音读谱。首次加载用时随网络和站点变化。 |

### 复查方法

运行以下任务时，将两个路径替换成本机的谱面样本目录。测试数据不随应用分发。曲库检查的文件列表见下方 0.1.0 记录。

```sh
./gradlew -p android :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:assembleRelease :app:lintDebug
./gradlew -p android :app:connectedDebugAndroidTest
./gradlew -p android :app:auditLibraries -Pfixtures=/absolute/path/to/fixtures
./gradlew -p android :app:auditMusic -PmusicFixtures=/absolute/path/to/music-fixtures
```

音源核对目录包含 Windows-31J 编码的 Textage 脚本 `titletbl.js`、`actbl.js`、`datatbl.js`、`bms2jsh.js` 及 `iidx/<slug>.html`，另有 UTF-8 编码的 `ddr/<id>.json`、`gtdr/<id>.dtx`（鼓谱）、`sdvx/<id>.json`。GTDR 和 SDVX 每曲取一份高难度谱面。编号由 [MusicIndex](../android/app/src/main/java/com/harroyuz/bemanichartviewer/data/Music.kt) 和[录音映射](../android/app/src/main/java/com/harroyuz/bemanichartviewer/data/Recordings.kt) 确定。

`auditMusic` 成功解析 386 份不同的谱面来源，检查整曲候选时长、试听片段范围，并将跨游戏合奏的起点与鼓谱音符时间比对。分段检查将全曲音符按数量分成三部分，容差为 ±35 ms。具体曲目数见[音源清单](music.md)。这些检查不涵盖逐首试听，也无法保证第三方站点持续可用。

---

# 0.1.0 验证记录

2026-12-14 在 Android 36.1 模拟器上检查。未使用真实账号，未在实体手机或蓝牙耳机上校准出音延迟。数据源会更新，以下数量为验证时的结果。

## 构建与签名

- `:app:testDebugUnitTest` 跑了 208 项测试，失败和跳过均为 0。测试覆盖 IIDX 解析和成绩匹配、DDR 时序与配置、GTDR 乐器等级映射、DTX 和弦与长押、SDVX 变拍和直角、跨字段筛选、循环起止点与音频时间换算。
- `:app:lintDebug` 有 0 个错误、36 个警告和 9 个提示。警告包含 SharedPreferences 扩展建议、固定屏幕方向、WebView JavaScript 开关等。
- `:app:assembleDebug` 和 `:app:assembleRelease` 均构建成功。Release 启用 R8 和资源压缩。检查 APK 条目，未包含歌曲音频、签名私钥或签名配置。
- 使用 `apksigner verify --print-certs` 对比本机 IIDX Release、DDR 0.1.0、新应用 Debug 和 Release。四份 APK 的签名证书 SHA-256 均为 `67bfbd21be50fe1846837eaf7f3f35390dac252df9a7d6d31b9cd9eaf766e67f`。沿用的证书名称为 Android Debug。APK 校验和与证书指纹用途不同。

## 曲库和播放抽查

| 游戏 | 核对范围 | 结果 |
| --- | --- | --- |
| IIDX | Textage、#CMFLG SP ANOTHER 12 | 模拟器曲库显示 2,727 首。打开 1,748 NOTE 谱面，检查跳转与播放。BJM 的网页登录表单与 Firenet 登录对话框可用，未验证实际登录和成绩同步。 |
| DDR | 3icecream、1116 | 1,553 首，11,692 张谱面。解析 1116 的九个槽位，模拟器检查 SP、DP、Constant 和切谱。 |
| GTDR | GDData、DAY DREAM | 索引中 1,610 首有 DTX，共 17,339 张。16,521 张对应的乐器标有音源，此数未逐张验证。核对鼓 9.99、吉他 9.96、贝斯 9.65 的 MASTER 谱。 |
| SDVX | sdvx.dev、编号 2374 等 | 模拟器曲库显示 2,385 首。抽查编号 1、1200、2100、2374 的谱面。用 MXM、18、NOTES 组合筛选编号 2374，命中 18.4。检查旋钮轨迹、BT 和 FX。 |

GTDR 的 `0305/d_mst.dtx` 在第 0 小节开始播放 BGM，初始 BPM 为 80。第一个鼓点位于第 4 拍之后，即 3.000 秒。对同一乐器的 Opus 在线解码，按 1 kHz 单声道采样首次超过检测阈值约为 3.002 秒。这只验证该样本的起始位置。模拟器音频输出已禁用，系统状态显示 Android Opus 解码器和 MediaPlayer 正常运行。检查了约 48–51 秒的 A–B 循环、跳转、切乐器及进入后台后暂停。

断网冷启动时系统显示无默认网络。再次打开上述四首已缓存曲目并跳转，均能读谱。GTDR 音乐在无网络时提示可重试，保留静音播放。曲绘属于系统可回收缓存，离线时可能只显示占位图。

## 离线复核

仅离线解析公开样本。样本不随源码分发。可在外部目录准备以下文件，再执行核对任务。

| 本地文件名 | 对应数据 |
| --- | --- |
| `ice.js`、`MDX.bin` | [3icecream 曲目表](https://3icecream.com/js/songdata.js)、[BJM 公开 MDX 曲库](https://assets.bjmania.com/mdb/MDX_mdb_3.bin) |
| `icechart.json` | [1116 谱面](https://3icecream.com/api/chart_info/006i1i6OOl1bPdql9ID8o6QQ6IIiqP0P) |
| `mdb.json` | [GDData 索引](https://gddata-mdb.selundine.top/mdb.json) |
| `0305-d_mst.dtx`、`0305-g_mst.dtx`、`0305-b_mst.dtx` | GDData 同域名下 `/0305/{d,g,b}_mst.dtx`，每个乐器一份。通道编号可参照 [DTXMania EChannel](https://github.com/BocuD/DTXmaniaNX/blob/master/DTXMania/Score%2CSong/EChannel.cs)。 |
| `smus.json`、`smus3.json` | sdvx.dev 下 `/api/frontend/browser/music?query=&size=100&offset=0` 和 `/api/frontend/browser/music?query=&size=200&offset=2000` |
| `schart.json`、`s1200.json`、`s2100.json`、`s2374.json` | sdvx.dev 下 `/api/chart/data/1/exhaust` 和 `/api/chart/data/{1200,2100,2374}/maximum` |

```sh
./gradlew -p android :app:auditLibraries -Pfixtures=/absolute/path/to/fixtures
```

## 代码来源

- [IIDX Chart Viewer](https://github.com/HarroYuz/iidx-chart-viewer/tree/c045daf9f1e118d23651ee53802fa5bfe954d44c) 提供 Textage、IIDX 播放器、BJM、Firenet 和项目构建基础。
- [DDR Chart Viewer](https://github.com/HarroYuz/ddr-chart-viewer/tree/a73cb5a513bd08a5d131cd63a6394a8a66395cd4) 提供 DDR 时间轴、3icecream 解析、曲绘和播放器。只保留读取公开曲库所需的 DDR protobuf 字段。
