# 0.2.0 在线音源

截至 2026-12-14，应用按谱面站点的稳定编号匹配下列音源。表内数字为不同游戏的曲目数。部分曲目同时提供混音和三轨合奏，两列有重叠。新版也支持逐曲添加自选音频链接。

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
