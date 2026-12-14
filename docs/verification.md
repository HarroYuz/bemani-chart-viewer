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
