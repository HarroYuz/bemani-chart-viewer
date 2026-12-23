# 成绩导入与排行

## 选择数据源

点顶部游戏，再点底栏的 **成绩**。IIDX 保留 BJM 和 Firenet 的成绩、历史与雷达。DDR、GTDR、SDVX 支持共用 BJM 登录，也可在本机导入文件。未登录时用文件即可。设置始终位于最右侧。

- **登录 BJM** 会打开站点自己的登录页。登录完成后同步当前游戏。已有登录会话时点 **同步 BJM**，也可在 **设置 → BJM 成绩同步** 中单独刷新其他游戏。首次登录不要求账号有 IIDX 成绩。
- **导入文件** 先显示有效谱面数和前三条记录，确认后替换当前游戏的文件成绩。点来源名称可以切回 BJM。账号成绩按游戏和 BJM 用户分开保存，文件成绩独立存放在当前设备。退出 BJM 后，DDR、GTDR、SDVX 的该账号成绩会隐藏，重新登录原账号可恢复。
- **点成绩卡片** 进入对应难度。**长按** 查看编号、通关灯和该来源提供的时间。首次加载时，成绩可能先于谱面站曲库返回，曲库载入后会自动关联。找不到唯一谱面时仍保留成绩，点击可查看详情。资料库暂未收录等级的成绩不会计入排行。
- **曲库 → 筛选 → 成绩** 可按已玩、未玩、通关、未通关、全连、Best 查找。筛选按当前模式和难度判断。没有本地关联的记录无法参与曲库筛选。

网络失败、空成绩、格式错误或账号变更不会用无效数据覆盖原快照。同步 SDVX 时如果只有个人雷达请求失败，仍会更新成绩和 Best 50。文件名与登录凭据不会用于跨设备同步。

## 各游戏的计算方式

| 游戏 | 入选规则 | 详情 |
| --- | --- | --- |
| DDR | SP、DP 各计 90 张，每组最多 30 张 | CLASSIC 至 X3，WHITE 为 2013 至 A，GOLD 从 A20 开始。只计正常通关以上，按整数等级与 Flare 灯查表，参考定数不参与计算。 |
| GTDR | DM 与 GF 各计 50 首，HOT、OTHER 各 25 首 | 鼓单独计算。吉他与贝斯同曲只取最高值。单曲 Skill 为难度 × 达成率 × 20，向下取至 0.01。AUTO、删除曲、CLASSIC 与失败成绩不参与。 |
| SDVX | 按∇版单谱面 VF 取前 50 张 | 单曲 VF 按难度、分数、通关系数与评级系数计算，每张向下取至 0.001。显示本地合计，资料中有账号 VF 时另行标注。相同曲目的不同谱面可以同时计入。 |

点 Flare 或 Best 50 页的分组卡片可单独看一组，再点一次恢复全部。SDVX 雷达页中，个人雷达来自账号或文件，谱面雷达来自 [sdvx.dev](https://sdvx.dev/)。点击维度可切换对应的谱面排行，点 **只看已玩** 限制为已匹配的成绩，点行尾 **雷达** 看单张谱面。缺少个人数据时页面会明确提示。

参照 [DDR WORLD 的 Flare Skill 说明](https://p.eagate.573.jp/game/ddr/ddrworld/teaser/info/info03.html)、[GITADORA Skill 说明](https://p.eagate.573.jp/game/gfdm/gitadora_galaxywave/p/howto/skill.html) 和 [BJM 的 SDVX ∇ 计算表](https://u.bjmania.com/chunk-3VJBMK6H.js)。不同曲库版本、分区删除状态和等级调整可能导致结果与机台不同。

## 文件格式

UTF-8 CSV 第一行写列名，后面每行一条成绩。字段含逗号时用双引号包裹，字段内部的双引号写两次。也可用相同字段的 JSON 对象数组，或用包含 `scores` 数组的 JSON 对象。每份文件只放一款游戏的数据。最多 12 MiB、100,000 条记录。示例里的分数和个人雷达均为测试数据。

| 字段 | 内容 |
| --- | --- |
| `game` | 可选。DDR、GTDR 或 SDVX。填写后必须与当前游戏一致。 |
| `song_id` | DDR 可填 3icecream 编号或已关联的 BJM m_code。GTDR 用 GDData 编号，SDVX 用曲目数字编号。也可改用 `title`，同名曲请用编号。 |
| `style` | DDR 为 SP 或 DP。GTDR 为 DRUM、GUITAR 或 BASS。SDVX 可省略。 |
| `difficulty` | 见下方表格。也接受谱面站内部难度代码。 |
| `score` | DDR 为 0–1,000,000，SDVX 为 0–10,000,000。文件中请写不含分隔符的整数。 |
| `achievement` | 仅 GTDR，写百分数，如 95.25 或 95.25%。最多两位小数。 |
| `group` | 仅 GTDR，必填 HOT、OTHER、CLASSIC 或 REMOVED。 |
| `grade`、`clear` | 评级与通关标记。也接受应用对应的数字编号。 |
| `flare` | 仅 DDR，可省略。NORMAL、I 至 IX、EX，或 0–10。 |
| `time` | 可选，Unix 秒时间。 |

| 示例 | 难度 | 评级 | 通关标记 |
| --- | --- | --- | --- |
| [DDR CSV](examples/ddr.csv) | BEG、BAS、DIF、EXP、CHA | AAA、AA+、AA、AA-、A+、A、A-、B+、B、B-、C+、C、C-、D+、D、E | FAILED、ASSIST、CLEAR、LIFE 4、FC、GFC、PFC、MFC |
| [GTDR CSV](examples/gtdr.csv) | BSC、ADV、EXT、MAS | E、D、C、B、A、S、SS | FAILED、CLEAR、FC、EXC |
| [SDVX JSON](examples/sdvx.json) | NOV、ADV、EXH、INF、GRV、HVN、VVD、XCD、NBL、MXM、ULT，以曲库为准 | D、C、B、A、A+、AA、AA+、AAA、AAA+、S | PLAYED、COMPLETE、HARD、MAXXIVE、UC、PUC |

普通 CSV 和 JSON 需要先载入对应曲库，之后可离线导入。SDVX 的 JSON 顶层可加 `player_radar`，依次为 NOTES、PEAK、TSUMAMI、TRICKY、HAND TRIP、ONE HAND 的数值乘以 100，例如 164.25 写为 16425。

### BJM 原始成绩 JSON

另支持 [DDR](https://u.bjmania.com/panel/ddr/score) 的 `ddr_scores`、[GITADORA](https://u.bjmania.com/panel/gitadora/score) 和 [SDVX](https://u.bjmania.com/panel/sdvx/score) 的 `best_scores` 结构，也可直接传入对应数组。文件不需要 Cookie 或账号。解析时只下载 [BJM 公共曲目表](https://assets.bjmania.com/mdb/ver.json)和 GTDR 的 HOT 列表，不会上传文件内容。

- DDR 使用 `m_code`、`note_type`、`score`、`rank`、`clear_kind`、`flare`、`time`。
- GTDR 使用 `music_id`、`fumen`、`perc`、`rank`、`auto_clear`、`clear`、`full_combo`、`excellent`。`perc` 为百分数乘以 100。
- SDVX 使用 `music_id`、`music_type`、`score`、`clear_type`、`score_grade`、`time`。

BJM 在线同步使用现有登录会话请求对应游戏的 gRPC-Web 接口，按曲库编号读取等级和难度。DDR 用 BJM 曲库与 3icecream 的曲名、曲师和等级关联，GTDR 与 SDVX 按曲目编号、乐器和难度关联。即使成绩无法打开谱面，仍按来源提供的有效等级参与计算。
