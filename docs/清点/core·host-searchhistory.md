# core / host/searchhistory 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `HistoryHostState` sealed interface，`core/host/searchhistory/SearchHistoryHost.kt:14`，文件 237 行 —— 历史态显式四态：Ready  Degraded  Empty  Failed。 为什么不用 null 或空列表代替状态：空历史与「数据链路失
- `HistoryMark` enum class，`core/host/searchhistory/SearchHistoryHost.kt:39`，文件 237 行 —— 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 *
- `HistoryResult` data class，`core/host/searchhistory/SearchHistoryHost.kt:52`，文件 237 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的历史态 @param mark 判定标记
- `HistoryStage` enum class，`core/host/searchhistory/SearchHistoryHost.kt:59`，文件 237 行 —— 宿主显式状态枚举，供视觉层按态分流；与 [HistoryHostState] 一一对应。 *
- `SearchHistoryHost` class，`core/host/searchhistory/SearchHistoryHost.kt:79`，文件 237 行 —— 搜索历史状态机（纯 JVM，无渲染、无存储、不读系统时钟）。 迁移口径： - 关键词归一：首尾 trim、连续空白折叠为单空格、小写归一；同
- `HistoryEntry` data class，`core/host/searchhistory/SearchHistoryModel.kt:10`，文件 65 行 ⚠同名2处 —— 一条搜索历史条目（纯数据，不含存储  平台类型）。 @param keyword 归一后上屏词面；同一归一键在历史中只保留一条 @param
- `HistoryState` data class，`core/host/searchhistory/SearchHistoryModel.kt:25`，文件 65 行 —— 历史只读快照：已排序条目列表 + 当前容量上限。 口径：条目顺序为 usedAtMs 降序（最新在前），同时刻按 keyword 字典序升序
- `HistoryEvent` sealed interface，`core/host/searchhistory/SearchHistoryModel.kt:36`，文件 65 行 —— 历史状态机输入事件封闭集合。 视觉层只把用户操作翻译成这些事件；归一化、去重、逐出、排序规则全部收口在 [SearchHistoryHost
- `SearchHistoryStats` data class，`core/host/searchhistory/SearchHistoryStats.kt:15`，文件 77 行 —— 历史状态机只读累计统计：事件总数、被拒数、合并数、逐出数、非法数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开， 避免
- `SearchHistoryStatsRecorder` class，`core/host/searchhistory/SearchHistoryStats.kt:40`，文件 77 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
