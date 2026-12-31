# 0.4.8 找歌与视频校时

2027-01-01 核对。曲库按游戏和曲目 ID 计数，同一首歌的不同难度合并，不同游戏及独立版本保留。Textage 只统计有谱面页和稳定编号的曲目，含家用版。各模式显示的曲数会因谱面可用性而不同。

| 游戏 | 全部记录 | 缺整曲 | 有直达页 | 其中有 B 站页 | 还需查找 |
| --- | ---: | ---: | ---: | ---: | ---: |
| IIDX | 2,750 | 1,246 | 604 | 35 | 642 |
| DDR | 1,557 | 355 | 143 | 9 | 212 |
| GTDR | 1,610 | 1,043 | 542 | 7 | 501 |
| SDVX | 2,394 | 1,743 | 287 | 28 | 1,456 |
| 合计 | 8,311 | 4,387 | 1,576 | 79 | 2,811 |

- **缺整曲** 按内置混音候选统计，不检查个人设备。4,387 条中有 908 条已有 YouTube 校时候选，1,016 条有 Key 音或合奏，15 条两者兼有。独立伴奏和分轨仍可在 GTDR 叠加。App 的「缺整曲」会扣除已设置整曲自选音源的曲目。
- **直达页** 按曲名、曲师、别名与版本匹配。1,537 条有发行信息或作者投稿，另 39 条只有 B 站玩家演示。79 条 B 站匹配包括 19 个游戏曲目的作者或厂牌投稿、60 个游戏曲目的玩家演示。不同游戏可能共用同一个页面。未计入通用搜索入口。
- **地区与版本** 记录了 115 条中国区、1,332 条日本区 Apple Music 匹配，地区跳转、专辑剪辑或账号权限可能影响可用性。还包括 [OTOTOY](https://ototoy.jp/_/default/p/4378789)、[KARENT](https://karent.jp/album/4205)、[COOL&CREATE](https://cool-create.cc/cd/cccd60/)、[hololive](https://hololive.hololivepro.com/music/ghost/)、[Bandcamp](https://tobyfox.bandcamp.com/track/heartache)、Spotify 和 B 站。25 条指向实体原声碟目录，例如 [Dragon Blade，第一碟第 18 轨](https://www.cdjapan.co.jp/product/KOLA-69)。这些是曲目线索，均未逐首验证播放、剪辑长度或校时。
- **打开方式** 在音源菜单选「找歌」。[页面索引](../android/app/src/main/resources/music/song-pages.tsv)只保存游戏、曲目编号、站点和页面标识符。只有点击后才会打开站点，外部页面不会进入音频下载和缓存。若需要离线联动，可导入有权使用的本地文件。
- **视频校时** 使用[官方嵌入播放器](https://developers.google.com/youtube/iframe_api_reference)。视频框跟随 Android 容器尺寸。断网、回调失联、加载或播放停滞会撤下故障画面，重试沿用当前位置。暂停或需要轻触播放时可直接操作可见的播放器。

## 离线复核

使用本地曲库快照生成 UTF-8 TSV、JSON 和可检索 HTML。输入目录应包含 Textage 的 `titletbl.js`、`actbl.js`、`cstbl.js`、`cstbl1.js`、`cstbl2.js`、`cltbl.js`、`stepup.js`、`datatbl.js`、`scrlist.js`，以及 `dance.js`、`MDX_mdb_3.bin`、`gtdr.json` 和按 offset 排列的 `voltex.jsonl`。该命令使用 App 的曲库解析和混音判定逻辑。更新曲库后可重新计算缺口，页面索引需单独复核。

```sh
./gradlew -p android --offline :app:auditBgmCoverage -Pfixtures=/path/to/catalogs -PauditOutput=/path/to/report
```

# 0.4.5 播放与视频校时

主谱面不再嵌入视频。独立窗口上方显示视频、下方显示可拖动的实际谱面；暂停并选取同一时间点，锁定联动预览，保存当前来源的偏移。本地录屏可提取音轨并缓存，之后在主谱面只播放音轨。YouTube 使用可见的官方嵌入播放器，不提取或缓存其音视频。

同曲不同难度优先自动启用上次选中的本地已缓存音源；当前难度独立绑定的本地录音不会串到其他难度。没有缓存时不会自动下载。

# 0.4.0 缓存伴奏

进入谱面后优先选择上次手选且仍可用的本地音源，再按整曲、合奏、单乐器、试听的顺序寻找缓存。试听优先级最低。准备完成后按播放键开始，不会自动跳到试听片段，也不会自动打开网页或下载缺失音频。仍可点击音乐开关关闭或重新加载，长按切换来源。

GTDR 的独立 BGM 要与可用的 Key 音一起加载。三轨齐全时合奏，只有当前乐器分轨时用这一轨。只缓存了伴奏、没有对应分轨时，进入谱面不会补下分轨。缓存清理与收藏保护规则见[设置说明](../README.md#缓存管理)。

# 0.3.0 在线音源

2026-12-14 核对。[索引](../android/app/src/main/resources/music)按游戏曲目编号匹配，每首最多保留三个社区音频候选。不同游戏中的同名曲分开统计。同一首歌可能同时有音频和录制。以下是匹配数，未逐首验证能否下载、嵌入或准确对齐。

| 游戏 | 有社区音频候选的曲目 | 有 YouTube 录制的曲目 | 录制条数 |
| --- | ---: | ---: | ---: |
| IIDX | 1,503 | 30 | 33 |
| DDR | 1,201 | 30 | 36 |
| GTDR | 564 | 36 | 41 |
| SDVX | 650 | 1,157 | 2,178 |
| 合计 | 3,918 | 1,253 | 2,288 |

## 来源和筛选

- [Zenius -I- vanisher](https://zenius-i-vanisher.com/v5.2/simfiles.php) 提供单曲页。参考[社区曲名与编号索引](https://github.com/gjhbfdty/all-simfiles)和公开曲包目录，按曲名、曲师、版本和别名匹配。四个游戏共引用 5,587 个不同的单曲编号。索引只包含编号、谱面标签和视频 ID。
- 单曲按需解析，例如 [DUAL STRIKER](https://zenius-i-vanisher.com/v5.2/viewsimfile.php?simfileid=53166)。直接读取公开 Ogg 等音频，MP3 可从站点提供的单曲包中流式读取指定条目。遇到视频优先的包会中止，找到音频即停止，不把压缩包或视频写入缓存。页面拒绝访问、无音频、格式不支持、解码失败或未校准的录音时长明显不符时可切换候选。
- SDVX 录制参考 [SDVX 譜面保管所](https://sdvx.in/sdvx.php)。其他游戏参考公开视频标题和说明，例如 [GTDR DAY DREAM](https://www.youtube.com/watch?v=UdMrtqhtwno) 和 [MODEL DD11](https://www.youtube.com/watch?v=1SboMK5j38Q)。部分录制含多个难度、现场声、解说或片头。若链接已失效，可按曲名搜索后粘贴另一条分享链接。
- YouTube 由可见的[官方嵌入播放器](https://developers.google.com/youtube/iframe_api_reference)播放，遵循[开发者政策](https://developers.google.com/youtube/terms/developer-policies)。应用只记录视频 ID、起点和偏移，不分离音轨，也不做离线缓存。可离线使用的录屏导入适用于用户有权使用的本地文件或 HTTPS 媒体直链。
- 导入录屏时读取首个支持的音频轨，保留压缩样本。AAC 输出单音轨 MP4，Android 10 及以上可处理支持的 Opus 音轨。远程分段读取仍可能传入部分视频数据。应用不保存视频文件。普通、收藏 BGM 和 Key 音的清理规则见[缓存管理](../README.md#缓存管理)。

## 校时样例

下列起点以谱面时间零点为基准，单位为毫秒。负值表示到达零点时音乐已经开始。程序保存每个游戏、曲目、来源的微调，完整配置见 [CommunityTiming.kt](../android/app/src/main/java/com/harroyuz/bemanichartviewer/player/CommunityTiming.kt)。

| 曲目 | 社区编号 | 起点 |
| --- | ---: | --- |
| Concertino in Blue | 53105 | GTDR、IIDX 和 SDVX −1700，DDR +12 |
| DAY DREAM | 38868 | GTDR −332，IIDX +2668 |
| VOLAQUAS | 54075 | DDR +16，SDVX 和 IIDX +12 |
| quasar | 4770 | IIDX −3856 |
| PULSE LASER | 23196 | SDVX −48 |
| ENDYMION | 32580 | DDR 和 SDVX +12 |
| AA | 58135 | IIDX +12 |
| Dragon Blade | 11 | DDR +12。三个候选都是约 95 秒的短版，已排除在约 117 秒的 GTDR 谱面之外。 |

## 原有混音、分轨与试听（0.2.0）

下表仅统计 0.2.0 已有的音源，和上面的社区单曲有重叠。表内数字为不同游戏的曲目数。部分曲目同时提供混音和三轨合奏，两列有重叠。新版也支持逐曲添加自选音频链接。

| 游戏 | 有整曲混音候选 | 跨游戏三轨合奏 | 官网试听 | 有内置音源的曲目 |
| --- | ---: | ---: | ---: | --- |
| IIDX | 52 | 60 | 1 | 110 |
| DDR | 31 | 71 | 1 | 101 |
| GTDR | 6 | 见曲库分轨标记 | 0 | 随 GD Data 更新 |
| SDVX | 16 | 56 | 1 | 71 |

## 选择音源

- 「混音」基于公开曲目、曲名及谱面时间范围筛选。点击图标才会请求远端音频。录音版本、地区可用性和时长可能发生变化。全部候选做过谱面时间范围检查，未逐首试听。
- 「合奏」按同一首歌的鼓、吉他和贝斯分轨合成，缺少人声及其他伴奏。跨游戏合奏用音符时间分段比对，应用内保存独立偏移。曲目映射见 [MusicMappings.kt](../android/app/src/main/java/com/harroyuz/bemanichartviewer/data/MusicMappings.kt)。
- 「试听」仅播放官网公开的短片段。音源下载完成后可离线复用，手动清理后再次点按会重新请求。请遵守各音源网站的使用条件。

## 在线混音候选

曲名链接到 [Smash Custom Music](https://smashcustommusic.net/) 的曲目信息页。数字为各游戏中相对谱面时间零点的音源起点，单位为毫秒。「自动」表示按该游戏的谱面在本机测算。「—」表示没有为这个版本配置该混音。

| 曲名 | 时长 | IIDX | DDR | GTDR | SDVX |
| --- | ---: | ---: | ---: | ---: | ---: |
| [& Intelligence](https://smashcustommusic.net/song/96837) | 1:55 | 自动 | — | — | — |
| [Afterimage d'Automne](https://smashcustommusic.net/song/97137) | 1:54 | 自动 | 自动 | 自动 | 自动 |
| [AGEHA](https://smashcustommusic.net/song/113462) | 1:58 | 自动 | — | — | — |
| [Another Phase](https://smashcustommusic.net/song/113461) | 1:39 | — | 自动 | — | — |
| [Anti-Matter](https://smashcustommusic.net/song/72860) | 1:36 | — | 自动 | — | 自动 |
| [Bad Maniacs](https://smashcustommusic.net/song/55460) | 1:57 | 自动 | 自动 | — | — |
| [BLACK JACKAL](https://smashcustommusic.net/song/97138) | 1:48 | 自动 | 自动 | — | — |
| [Blew My Mind](https://smashcustommusic.net/song/64499) | 1:37 | — | 自动 | — | — |
| [BLO§OM](https://smashcustommusic.net/song/97139) | 2:01 | 自动 | — | — | — |
| [Blue Rain](https://smashcustommusic.net/song/63119) | 1:54 | 自动 | — | — | — |
| [BLUE STRAGGLER](https://smashcustommusic.net/song/47139) | 1:46 | 自动 | — | — | — |
| [Candy Galy](https://smashcustommusic.net/song/63120) | 2:00 | 自动 | — | — | — |
| [CANDY☆](https://smashcustommusic.net/song/120851) | 1:30 | — | 自动 | — | — |
| [Carmina](https://smashcustommusic.net/song/97142) | 2:00 | 自动 | — | — | — |
| [Carry Me Away](https://smashcustommusic.net/song/97141) | 2:01 | 自动 | — | — | 自动 |
| [Catch Our Fire!](https://smashcustommusic.net/song/97140) | 1:58 | 自动 | 自动 | 自动 | 自动 |
| [Colorful Cookie](https://smashcustommusic.net/song/55462) | 1:51 | 自动 | — | — | — |
| [CONTRACT](https://smashcustommusic.net/song/58506) | 1:43 | 自动 | — | — | — |
| [Cosmic Cat](https://smashcustommusic.net/song/64456) | 2:06 | 自动 | — | — | — |
| [Critical Crystal](https://smashcustommusic.net/song/58217) | 1:52 | 自动 | — | — | — |
| [D](https://smashcustommusic.net/song/55281) | 1:57 | 自动 | — | — | — |
| [Decade](https://smashcustommusic.net/song/42031) | 1:47 | — | 自动 | — | — |
| [Donkey Donk](https://smashcustommusic.net/song/83770) | 2:00 | 自动 | — | — | — |
| [DUE TOMORROW](https://smashcustommusic.net/song/124974) | 1:37 | 自动 | — | — | — |
| [Elemental Creation](https://smashcustommusic.net/song/47128) | 2:03 | 408 | 408 | — | 972 |
| [exotic ethnic](https://smashcustommusic.net/song/120838) | 1:33 | — | 自动 | — | — |
| [EXTREME MACH COLLIDER](https://smashcustommusic.net/song/46079) | 1:56 | 自动 | — | — | — |
| [F](https://smashcustommusic.net/song/54927) | 1:50 | 自动 | — | — | — |
| [Flashes](https://smashcustommusic.net/song/64131) | 1:52 | 自动 | — | — | — |
| [GAIA](https://smashcustommusic.net/song/46077) | 1:58 | 自动 | 自动 | — | 自动 |
| [GAIA -GITADORA EDITION-](https://smashcustommusic.net/song/46074) | 1:57 | — | — | 自动 | — |
| [gigadelic](https://smashcustommusic.net/song/64458) | 2:02 | 自动 | — | — | — |
| [GOLD RUSH](https://smashcustommusic.net/song/63139) | 1:35 | 自动 | 自动 | — | — |
| [Gravigazer](https://smashcustommusic.net/song/55478) | 1:48 | 自动 | — | — | — |
| [HAERETICUS](https://smashcustommusic.net/song/54928) | 1:46 | 自动 | — | — | — |
| [HYENA](https://smashcustommusic.net/song/54550) | 1:56 | 自动 | 自动 | — | 自动 |
| [ICARUS](https://smashcustommusic.net/song/55282) | 2:04 | 自动 | — | — | — |
| [Illegal Function Call](https://smashcustommusic.net/song/113464) | 2:03 | 自动 | 自动 | — | — |
| [In Heaven](https://smashcustommusic.net/song/58208) | 1:56 | 自动 | — | — | — |
| [IX](https://smashcustommusic.net/song/55468) | 2:00 | 自动 | 自动 | — | 自动 |
| [Kailua](https://smashcustommusic.net/song/55469) | 1:47 | 自动 | — | — | — |
| [MAX 300](https://smashcustommusic.net/song/120855) | 1:31 | — | 自动 | — | — |
| [MAXIMIZER](https://smashcustommusic.net/song/60978) | 1:33 | — | 自动 | — | — |
| [MENDES](https://smashcustommusic.net/song/55470) | 1:48 | 自动 | — | — | — |
| [Mermaid Girl](https://smashcustommusic.net/song/97063) | 1:57 | 自动 | 自动 | — | 自动 |
| [Monkey Business](https://smashcustommusic.net/song/64500) | 1:54 | 自动 | 自动 | — | — |
| [PARADISE LOST](https://smashcustommusic.net/song/58203) | 2:06 | 自动 | — | — | — |
| [PARANOIA survivor MAX](https://smashcustommusic.net/song/113458) | 1:31 | — | 自动 | — | — |
| [Pharaoh](https://smashcustommusic.net/song/63128) | 1:38 | 自动 | — | — | — |
| [Pink Rose](https://smashcustommusic.net/song/29080) | 1:28 | — | 自动 | — | — |
| [POSSESSION](https://smashcustommusic.net/song/54551) | 1:44 | 自动 | 自动 | — | — |
| [Proof of the existence](https://smashcustommusic.net/song/54542) | 2:08 | 自动 | 自动 | — | — |
| [PULSE LASER](https://smashcustommusic.net/song/54683) | 1:39 | — | — | — | 1116 |
| [ra'am](https://smashcustommusic.net/song/58222) | 1:42 | 自动 | — | — | — |
| [Red. by Full Metal Jacket](https://smashcustommusic.net/song/63129) | 1:58 | 自动 | 自动 | — | — |
| [SABER WING](https://smashcustommusic.net/song/61889) | 1:45 | 自动 | 自动 | — | — |
| [Sol Cosine Job 2](https://smashcustommusic.net/song/55284) | 1:59 | 自动 | — | — | — |
| [Squeeze](https://smashcustommusic.net/song/50798) | 1:43 | 自动 | 自动 | — | 自动 |
| [Squeeze -GITADORA Mix-](https://smashcustommusic.net/song/55481) | 1:44 | — | — | 自动 | — |
| [STEEL NEEDLE](https://smashcustommusic.net/song/58205) | 1:53 | 自动 | — | — | 自动 |
| [StrayedCatz](https://smashcustommusic.net/song/83651) | 2:02 | 自动 | 自动 | — | 自动 |
| [Synergy For Angels](https://smashcustommusic.net/song/58225) | 1:49 | 自动 | 自动 | — | 自动 |
| [TYCOON](https://smashcustommusic.net/song/54684) | 1:44 | — | 自动 | — | 自动 |
| [WONDER WALKER](https://smashcustommusic.net/song/58227) | 2:02 | 自动 | — | — | — |
| [X-treme Grade](https://smashcustommusic.net/song/110603) | 1:54 | — | — | 自动 | — |
| [X↑X↓](https://smashcustommusic.net/song/55482) | 2:05 | 自动 | — | — | — |
| [お米の美味しい炊き方、そしてお米を食べることによるその効果。](https://smashcustommusic.net/song/58221) | 1:55 | 40 | 1300 | 1304 | 672 |
