# core / lexicon/rhyme2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `RhymeEntry` data class，`core/lexicon/rhyme2/Pingshui.kt:11`，文件 75 行 —— 平水韵 106 韵条目快照：韵目代表字 → 韵部编号。 @property title 韵目代表字（如「东」） @property sect
- `Pingshui` object，`core/lexicon/rhyme2/Pingshui.kt:26`，文件 75 行 —— 平水韵韵目表（106 韵口径：上平 15、下平 15、上声 29、去声 30、入声 17）。 判定口径： - 只收韵目代表字；韵内其余归属字
- `RhymeStats2` data class，`core/lexicon/rhyme2/RhymeStats.kt:11`，文件 59 行 —— 查韵统计只读快照。 @property lookups 累计查韵次数（命中 + miss + invalid 合计） @property m
- `RhymeStatsRecorder` class，`core/lexicon/rhyme2/RhymeStats.kt:31`，文件 59 行 —— 可变累加器：每次查韵回执就地递增；[snapshot] 冻结一帧，后续改动不回写快照。 为什么统计独立成件：韵目表与声调判定门面不承担对账口
- `Tone2` enum class，`core/lexicon/rhyme2/Tone.kt:9`，文件 35 行 —— 中古四声归类；[INVALID] 表示调类无法判定。 对照口径：中古平、上、去、入四声。现代普通话无入声（旧入声字派入阴平、阳平、 上、去）
