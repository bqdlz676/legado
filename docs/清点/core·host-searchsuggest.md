# core / host/searchsuggest 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `SuggestHostState` sealed interface，`core/host/searchsuggest/SearchSuggestHost.kt:14`，文件 195 行 —— 建议态显式四态：Ready  Degraded  Empty  Failed。 为什么不用 null 或空列表代替状态：无关键词与「有结果但
- `SuggestMark` enum class，`core/host/searchsuggest/SearchSuggestHost.kt:39`，文件 195 行 —— 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 *
- `SuggestResult` data class，`core/host/searchsuggest/SearchSuggestHost.kt:52`，文件 195 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的建议态 @param mark 判定标记
- `SuggestStage` enum class，`core/host/searchsuggest/SearchSuggestHost.kt:59`，文件 195 行 —— 宿主显式状态枚举，供视觉层按态分流；与 [SuggestHostState] 一一对应。 *
- `SearchSuggestHost` class，`core/host/searchsuggest/SearchSuggestHost.kt:78`，文件 195 行 —— 搜索建议状态机（纯 JVM，无网络、无渲染、不读系统时钟）。 迁移口径： - [SuggestEvent.Input] 只改关键词并置 pe
- `SuggestItem` data class，`core/host/searchsuggest/SearchSuggestModel.kt:10`，文件 56 行 —— 一条搜索建议条目（纯数据，不含网络  平台类型）。 @param text 建议词面；上屏直接展示 @param source 来源标识（如
- `SuggestState` data class，`core/host/searchsuggest/SearchSuggestModel.kt:23`，文件 56 行 —— 建议只读快照：当前关键词、条目列表、是否等待结果。 @param keyword 当前输入词；空串表示尚未输入关键词 @param item
- `SuggestEvent` sealed interface，`core/host/searchsuggest/SearchSuggestModel.kt:35`，文件 56 行 —— 建议状态机输入事件封闭集合。 视觉层只把输入与网络回执翻译成这些事件；排序、前缀兜底、超时口径全部收口在 [SearchSuggestHos
- `SearchSuggestStats` data class，`core/host/searchsuggest/SearchSuggestStats.kt:15`，文件 77 行 —— 建议状态机只读累计统计：事件总数、被拒数、排序数、兜底置后数、超时数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开， 
- `SearchSuggestStatsRecorder` class，`core/host/searchsuggest/SearchSuggestStats.kt:40`，文件 77 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
