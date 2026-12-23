# core / host/dictlookup 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `DictLookupHost` class，`core/host/dictlookup/DictLookupHost.kt:13`，文件 91 行 —— 词典查词与历史宿主（纯 JVM，无 IO  协程  日志  随机  系统时钟）。 规则口径： - 匹配：[LookupMode.Exact]
- `LookupEntry` data class，`core/host/dictlookup/DictLookupModel.kt:16`，文件 44 行 —— 一条查词历史条目。 @property word 查词词面；历史去重按大小写不敏感的词面归一键判定。 @property dictId 命中
- `LookupHit` data class，`core/host/dictlookup/DictLookupModel.kt:30`，文件 44 行 —— 候选命中条目（来自词典池的一条待匹配结果）。 @property word 词条词面。 @property fromDict 来源词典标识。
- `LookupMode` enum class，`core/host/dictlookup/DictLookupModel.kt:39`，文件 44 行 —— 查词匹配模式：[Exact] 全等；[Prefix] 前缀；[Fuzzy] 包含（子串）。
- `DictStatsSnapshot` data class，`core/host/dictlookup/DictLookupStats.kt:10`，文件 59 行 —— 查词统计只读快照（供后续壳层接线观测打点，不参与匹配与历史判定）。 @property lookups 发起的查词次数（空词不计数）。 @p
- `DictLookupStats` class，`core/host/dictlookup/DictLookupStats.kt:22`，文件 59 行 —— 查词累计计数器（不可变；bump  merge 均返回新实例，不就地改）。 口径：[lookups] = 每一次有效查词；[hits] = 
