# core / lexicon/gloss2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `GlossStats2` data class，`core/lexicon/gloss2/GlossStats.kt:11`，文件 34 行 —— 义项层统计只读快照。 @property senseCount 入库义项总数（不含被去重的 dup） @property dupCount 
- `RankEntry` data class，`core/lexicon/gloss2/Rank.kt:10`，文件 30 行 —— 待排序义项条目：义项文本、使用频次、首见序号（同频破合用，序号小者在前）。 @property sense 义项文本 @property f
- `Rank2` object，`core/lexicon/gloss2/Rank.kt:20`，文件 30 行 —— 义项排序器：频次降序；同频按首见序；频次为 0 一律沉末位。 口径： - 非零频条目先排，freq 大者在前；freq 相等按 firstS
- `DupResult` enum class，`core/lexicon/gloss2/Sense.kt:4`，文件 47 行 —— 义项入账回执：ADDED 新义项；DUP 同词同义项重复；REJECTED 脏输入。 *
- `SenseRegistry` class，`core/lexicon/gloss2/Sense.kt:14`，文件 47 行 —— 义项登记表：词 → 义项列表；同词同义项去重并标 dup。 口径： - 义项按首见序保留；重复加入完全相同的义项不二次入库，dupCount
