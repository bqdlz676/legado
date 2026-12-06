# core / host/tocsearch 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `TocSearchHost` class，`core/host/tocsearch/TocSearchHost.kt:20`，文件 162 行 —— 目录搜索状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - 关键词 trim 后大小写不敏感包含匹配；空关键词清空
- `TocRow` data class，`core/host/tocsearch/TocSearchModel.kt:17`，文件 78 行 —— 目录单条条目（不可变）。 @property index 条目在目录中的 0 起始位次，命中列表按它升序。 @property title 
- `TocSearchState` data class，`core/host/tocsearch/TocSearchModel.kt:30`，文件 78 行 —— 目录搜索快照（不可变，外部只读）。 @property rows 全量目录条目；DataReady 下发。 @property keywor
- `TocSearchEvent` sealed interface，`core/host/tocsearch/TocSearchModel.kt:38`，文件 78 行 —— 目录搜索链封闭事件集合：视觉侧发动作，收口规则落在 [TocSearchHost]。 *
- `TocSearchMark` enum class，`core/host/tocsearch/TocSearchModel.kt:65`，文件 78 行 —— 本包内收口标记。 [PLAIN] 常规更新； [WRAPPED] 游标在命中环上回绕； [REJECTED] 无命中时 Next  Prev
- `TocSearchStage` enum class，`core/host/tocsearch/TocSearchModel.kt:72`，文件 78 行 —— 宿主三态：[Ready] 就绪；[Degraded] 出现过回绕；[Empty] 无目录；[Failed] 预留对称位。 *
- `TocSearchStats` data class，`core/host/tocsearch/TocSearchStats.kt:10`，文件 32 行 —— 目录搜索统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 无命中时 Next  Prev 被
