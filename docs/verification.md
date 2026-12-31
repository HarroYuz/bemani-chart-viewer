# 0.4.8 验证记录

2027-01-01 在 Android 36.1 隔离模拟器上验证。测试未使用账号或在线歌曲。

- **黑屏定位** 在 Android System WebView 134.0.6998.135 上，本地页面已加载，外层 WebView 为 1080 × 1080 物理像素，内部 iframe 却只有 411 × 0 CSS 像素。单独延长等待、使用视口单位均不能恢复。指定原生视图的宽高为 MATCH_PARENT 后，同一 iframe 实测为 411 × 411，中心像素从背景色 #191B24 恢复为测试内容 #26B66B。最终测试复用正式播放器的网页和 CSS，将 iframe 内容替换为无网络的本地色块，检查最小尺寸、中心及下边缘像素和下方谱面越界绘制。校时窗口的谱面没有覆盖视频区域。
- **失败恢复** 在飞行模式下，SDVX 的 #Fairy_dancing_in_lake 可以打开校时窗口，提示未联网，重试仍显示原因，换源直接进入带 B 站玩家演示的找歌页。时钟停滞、初始化失败、过期回调和播放器要求用户手动点击均有单测。另行启用仓库的联网测试，非音乐口述短片在连接阶段返回 WebView -6，未能实测 YouTube 在线画面与时钟，不能据此断定具体手机上的原因。
- **音频** 两个设备测试改为共享隔离目录以符合 AudioFiles 的进程级初始化。合成素材的独立伴奏与分轨时钟、冷启动加密音频回读、视频只留音轨均通过。
- **曲目清单** 使用四个曲库的本地快照重算缺口，校验 [页面索引](../android/app/src/main/resources/music/song-pages.tsv) 的 1,736 行，拒绝重复站点、非预期域名与格式，不把网页交给音频下载器。离线浏览器验证游戏切换、搜索、分页、空结果和 360 像素宽度。统计与使用限制见[音乐说明](music.md)。
- **构建** Debug 和 Release 各 343 项 JVM 测试通过，未跳过。14 项常规 Android 测试通过。Debug 和 Release Lint 各 0 个错误、43 个警告、8 个提示。versionCode 12，包名不变，证书与 0.4.1、0.4.3 一致。Release APK 共 2,955,426 字节，SHA-256 为 `83b3516477f3ec91a5dee535183496bb2fa0fbbdbe8ee3301b9558929f7643f3`。已核对压缩包内页面索引与源码一致，不含媒体文件或私钥。

---

# 0.4.4 验证记录

- 三轨合奏调为当前乐器 50% 振幅，其余各 25%，保留原有等权非 GTDR 合奏与独立 BGM；合成信号测试验证振幅、峰值和缓存隔离。
- GTDR 分轨仅由曲目、乐器确定，不具备难度维度，不标作谱面专用音源。当前乐器、难度的手动选择和本地音频/录屏绑定独立保存，未绑定/未显式选择时默认静音，仍可手动试听整曲。谱面专用音源由用户确认、提供。
- 离线 `auditGtdrDifficulty` 只比较用户提供的两份同乐器 DTX，在 BGM 起点对齐后分别计算时间重合、精确轨道/和弦掩码重合、低/高难度独有以及同时刻额外高难度击打。忽略 WAIL 和持续时长；不输出逐个音符，不处理音频。合成反例说明不能无条件假定子集，仓库内没有可实证统计的配对真实谱面。
- 曲库与播放器复用 IIDX 共享元素（240ms）及设置开合（160ms）动效，遵循关闭视觉效果设置，退出时及时释放实际播放器。UI 仍待手机实测。
- 验证：311 项单元测试通过，0 失败；Release 构建与 vital lint 通过，签名与 v0.4.3 一致。新增难度音源作用域、音符集合比较和动效共享标识测试。离线审计入口也用人工构造的两份测试谱面实际运行成功：低 2、高 3、按时间重合 2、严格重合 1、低独有 1、高独有 2，额外高难度击打同刻重叠数 1。

本地离线比较用法（两份合法本地 DTX）：

```sh
./gradlew -p android :app:auditGtdrDifficulty -Pinstrument=DRUM -PlowerDtx=/path/to/lower.dtx -PhigherDtx=/path/to/higher.dtx -PtoleranceMs=5
```

---

# 0.4.3 验证记录

- 以独立 IIDX v1.3.2 为界面参考：DDR、GTDR、SDVX 筛选实时生效，保留原有筛选条件；播放器采用统一 BPM、进度、NOTE、MEASURE 和设置预览。SDVX 的 NOTE* 表示谱面段计数，不等同机台连击数。
- 三轨合奏按当前谱面乐器 70%、其余各 15% 的振幅混音，保留独立伴奏、单轨及校时偏好；合成信号测试验证权重、满量程与缓存隔离。未获取任何音乐文件进行验证。
- 播放及静音预览时设置常亮，暂停或退出释放；设置关闭后还原原播放位置。真实手机显示、触控与常亮待实测。
- Android SDK 36 / Gradle 8.13 / JDK 21，`:app:testDebugUnitTest :app:assembleRelease` 构建成功，302 项单元测试通过，0 失败。应用 ID 和签名保持一致，versionCode 7。

---

# 0.4.2 验证记录

## 鼓谱配色

按 [GITADORA GALAXY WAVE DELTA 官方默认九轨示意图](https://p.eagate.573.jp/game/gfdm/gitadora_galaxywave_delta/p/img/howto/top/howto_game_04.png) 校准显示色。高音桶鼓 HT 为黄绿、低音桶鼓 LT 为红、落地桶鼓 FT 为橙；保留九轨顺序、DTX 通道映射及踏板模式。`DrumPaletteTest` 检查九条轨道、芯片掩码和踏板行为。

## BJM 登录

- 四款游戏共享串行会话，WebView CookieManager 为唯一凭据来源；按 URL 匹配 Cookie 并保存服务器更新，不自动跟随带凭据的重定向。
- 将登录验证与主动退出分离，账号持久化在绑定前完成；暂时网络/权限异常保留已保存账号及成绩。登录页面活动时暂停其它游戏的成绩同步。
- 新增脱敏诊断及有限次数恢复。`BjmSessionTest` 与 `BjmScoreRpcTest` 覆盖会话锁、Activity guard、HTTP 重定向、gRPC 状态及一次重试等。
- Android SDK 36 / Gradle 8.13 / JDK 21，`:app:testDebugUnitTest :app:assembleRelease` 构建成功，292 项单元测试通过，0 失败，release vital lint 通过。包名、签名证书与 v0.4.1 一致（versionCode 6）。本次未使用真实 BJM 账号，记住登录的实际有效期和手机端跨游戏同步仍待实测。

---

# 0.4.1 验证记录

2026-12-24 使用 Android 36.1 临时模拟器和合成成绩检查升级、展示和切换难度。没有使用真实 BJM 账号。

## IIDX 成绩同步

- 0.4.0 的 `GetIidxScores` 默认发出 0 字节的 POST。对照 [BJM 网页客户端](https://u.bjmania.com/chunk-P4PO7SUA.js)，它创建默认账号的空消息，在序列化后加上 [gRPC-Web](https://github.com/grpc/grpc/blob/master/doc/PROTOCOL-WEB.md) 的消息帧。0.4.1 与另三款游戏共用请求实现，IIDX 请求体为 `00 00 00 00 00`。
- 用 OkHttp 拦截器核对实际请求方法、路径、请求头、长度和内容。验证 HTTP 400 只发一次，错误包含方法名且不暴露响应正文。HTTP 419 只刷新一次并重新发送同样的消息。拒绝非零 gRPC 状态、帧截断、空成绩及混有无效记录的响应。成绩消息中的业务字段 `status=1` 仍可正常解码。
- 对真实站点做匿名检查，没有会话校验信息时收到 HTTP 419，携带匿名会话校验信息时两种请求都收到 HTTP 401。没有进入登录后的成绩处理阶段，无法断言用户遇到的 HTTP 400 只由请求帧引起。Firenet 未改动。

## 视觉与数据回归

- DDR 独立版的 16 个评级和 10 个 Flare 文件与源码逐字节一致。对压缩后的 Release APK 解码，26 个图标的尺寸与可见像素全部匹配。设备测试核对所有评级编号、Flare I 至 IX 及 EX 的资源，并验证 NORMAL、其他游戏均不出现 Flare 徽章。
- 使用 0.4.0 导入的 6 张 DDR、7 张 GTDR、4 张 SDVX 合成成绩检查更新后的曲库、成绩、排行和预览。DDR SP 四张 VOLAQUAS 合计 3,416。GTDR 的鼓、吉他与贝斯分别显示达成率，DM 为 190.30，GF 为 335.62。SDVX 合计 1.237 VF，雷达的“只看已玩”显示四张谱面的评级和通关状态。GTDR 和 SDVX 使用 Compose 绘制的字标和色块。
- 在 1080 × 2400 的屏幕上从有成绩的 DDR EXPERT 切换到没有成绩的 BEGINNER。默认 420 dpi、1 倍字号下两张谱面的轨道顶边均为第 843 像素，540 dpi、2 倍字号下均为第 1,406 像素，坐标从 0 开始。另检查了大字号下四款游戏名称、GTDR 模式选择、DDR 小数等级和 SDVX 曲库标题。

## 构建与交付

- Debug、Release 各通过 283 项 JVM 测试，跳过、失败与错误为 0。8 项 Android 设备测试通过。两套 Lint 报告均为 0 个错误、38 个警告、8 个提示。
- [GitHub 草稿](https://github.com/HarroYuz/bemani-chart-viewer/releases/tag/untagged-dcd026553454f0b6af53) 仅包含 `bemani-chart-viewer-v0.4.1.apk`，2,870,300 字节，SHA-256 为 `75f9933432e1f79627874d1c395d037d8b5ab4fdadbcbc95decd9f7cee3b630b`。回下载后与本地 APK 逐字节一致，压缩包与签名验证通过。应用 ID 不变，versionCode 为 5。签名证书与 0.4.0 相同，SHA-256 为 `67bfbd21be50fe1846837eaf7f3f35390dac252df9a7d6d31b9cd9eaf766e67f`。
- 在第二台空白模拟器安装 0.4.0。首次获取 DDR 曲库连接中断，重试后加载了 1,557 首曲目。通过文件选择器分别导入 DDR、GTDR、SDVX 成绩后开启飞行模式并关闭 Wi-Fi，直接用草稿中回下载的 APK 覆盖安装。应用编号与首次安装时间未变，冷启动成功。离线逐页检查了 DDR 的 4 张 SP 和 2 张 DP、GTDR 的 4 张鼓、2 张吉他和 1 张贝斯、SDVX 的 4 张谱面，共 17 张。升级前后 DDR SP 为 3,416、DP 为 744，GTDR GF 为 335.62，SDVX VF 为 1.237。

# 0.4.0 验证记录

2026-12-23 使用 Android 36.1 只读模拟器。测试成绩为合成数据，曲库与谱面为公开数据。没有使用真实账号请求个人成绩，也没有测量手机扬声器或蓝牙延迟。

## 安装和签名

- Debug 和 Release 各运行 271 项 JVM 测试，失败、错误、跳过均为 0。6 项设备测试通过。两套 Lint 报告均为 0 个错误、38 个警告、8 个提示。
- 应用 ID 为 `com.harroyuz.bemanichartviewer`，versionCode 为 4，最低 API 26。R8 Release 与 0.3.0 的签名证书 SHA-256 均为 `67bfbd21be50fe1846837eaf7f3f35390dac252df9a7d6d31b9cd9eaf766e67f`，证书名称为 Android Debug。
- [GitHub 草稿](https://github.com/HarroYuz/bemani-chart-viewer/releases/tag/untagged-a12f431240973d9c7fcb)中的 `bemani-chart-viewer-v0.4.0.apk` 为 2,679,408 字节，SHA-256 为 `692d6b77dcadf00f10d064ef94196ce8320ecd7a72a73c581f0863f3ac1b3ad9`。回下载后 `cmp` 一致，`apksigner verify` 通过。另一个只读实例直接从 0.3.0 覆盖安装该附件，版本从 3 变为 4，应用编号与首次安装时间保持不变，可冷启动。
- 核对 APK 压缩包完整性、文件名和常用媒体文件头。未发现歌曲、视频或私钥。音乐 TSV 和 Flare 计分表与源文件逐字节一致。

## 成绩与导航

- 用系统文件选择器导入[三份本地样例](examples)。DDR SP 为 1,944，DP 为 744，失败谱面未入选。GTDR 选中 GF 后 DAY DREAM 仅计贝斯 189.62。SDVX 同曲三个难度合计 1.096 VF。检查了个人雷达、谱面雷达、按维度切换、只看已玩、Best 与缓存组合筛选、成绩跳转和长按详情。
- 在曲库、成绩、排行、雷达和设置间切换游戏。IIDX 保留雷达，DDR 提供 Flare，GTDR 提供 Best 50，SDVX 同时显示 Best 50 和雷达。设置固定最右。重新安装同签名 Release 后，三款游戏的本地成绩、模式与缓存均可读回。
- 在回下载的 Release 中导入 BJM 格式的合成 JSON，实时读取公开 MDX、M32、HOT、KFC 数据。DDR 识别 m_code 38572 的 SP EXP 与 DP DIF。首次同步完成前显示未关联，3icecream 加载完 1,553 首曲目后自动关联，SP 单张得分 1,040。GTDR 的 Shower of Love 计入 HOT 146.00，DAY DREAM 计入 OTHER 189.62，GF 合计 335.62。SDVX 的 VOLAQUAS MXM 和 EXH 合计 0.773 VF，2,386 首曲库加载完成后自动关联两张谱面。
- JVM 测试构造二进制 gRPC-Web 帧，覆盖三款成绩接口、SDVX 资料、版本选择、空响应、截断、异常状态、个人雷达缺失、账号隔离和非法文件。实际账号的权限与返回内容仍需登录后验证。

### 公开曲库关联

按 BJM 曲目表中有等级的谱面槽位生成测试成绩，调用应用的实际解析、计分和关联代码。下表是谱面关联数量，不代表有相同数量的账号成绩或已成功加载其音符。

| 游戏 | BJM 有等级谱面 | 谱面站收录 | 确认关联 | 备注 |
| --- | ---: | ---: | ---: | --- |
| DDR | 11,316 | 11,702 | 11,304 | 统一引号与零宽空格后按整数等级校验，歧义项保留成绩 |
| GTDR | 19,809 | 17,339 | 17,269 | BJM 含删除曲和 CLASSIC 等，23 张关联谱面等级有差异，BJM 同步按 BJM 计算 |
| SDVX | 8,673 | 8,911 | 8,665 | 按 ID 与难度匹配，等级一致，52 张谱面的题名字形或编码不同 |

复查时将 3icecream 的 `dance.js`、GDData 的 `gtdr.json`、每行一页的 `voltex.jsonl` 和 `MDX_mdb_3.bin`、`M32_mdb_11.bin`、`M32_hot_11.bin`、`KFC_mdb_7.bin` 置于同一个目录。运行 `./gradlew -p android :app:auditScores -Pfixtures=/绝对路径`。不需要个人登录信息。

## 播放和离线

- 在模拟器加载 Textage 的 #CMFLG SP ANOTHER 12 和 GTDR 的 DAY DREAM 贝斯分轨。飞行模式冷启动后，IIDX 可读取 1,748 个音符，GTDR 在进入贝斯 MAS 时自动启用分轨，明确标注无 BGM。
- 用 Android 文件选择器导入合成的 WAV。移走原文件、强制停止应用后，SDVX VOLAQUAS MXM 仍在离线进入时显示音乐已开启，等待手动播放，播放后进度推进。DDR VOLAQUAS DP 可按成绩跳转并离线读谱。
- 设备测试检查 WAV 和 Ogg 经过媒体探测后仍能逐字节读回，GTDR 的独立 BGM 和三份 Opus 分轨同步合奏，缓存缺失时自动路径不会调用下载器，手动关闭后不会在同次进入时重新开启。视频导入仍仅留音轨。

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
