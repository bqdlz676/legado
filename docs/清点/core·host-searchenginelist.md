# core / host/searchenginelist 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `EngineHostState` sealed interface，`core/host/searchenginelist/SearchEngineListHost.kt:14`，文件 219 行 —— 引擎列表态显式四态：Ready  Degraded  Empty  Failed。 为什么不用 null 或空列表代替状态：空列表与「有引擎
- `EngineMark` enum class，`core/host/searchenginelist/SearchEngineListHost.kt:40`，文件 219 行 —— 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 *
- `EngineResult` data class，`core/host/searchenginelist/SearchEngineListHost.kt:53`，文件 219 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的引擎列表态 @param mark 判定
- `EngineStage` enum class，`core/host/searchenginelist/SearchEngineListHost.kt:60`，文件 219 行 —— 宿主显式状态枚举，供视觉层按态分流；与 [EngineHostState] 一一对应。 *
- `SearchEngineListHost` class，`core/host/searchenginelist/SearchEngineListHost.kt:79`，文件 219 行 —— 搜索引擎列表状态机（纯 JVM，无网络、无渲染、不读系统时钟）。 迁移口径： - 全部引擎禁用时 [EngineEvent.Select] 
- `EngineItem` data class，`core/host/searchenginelist/SearchEngineListModel.kt:11`，文件 62 行 —— 一个搜索引擎条目（纯数据，不含网络  平台类型）。 @param id 引擎唯一标识，稳定不变 @param name 展示名；空白时由 H
- `EngineState` data class，`core/host/searchenginelist/SearchEngineListModel.kt:24`，文件 62 行 —— 引擎列表只读快照：引擎条目 + 当前选中引擎 id。 @param engines 上屏引擎，按 order 升序、序号冲突按 id 字典序
- `EngineEvent` sealed interface，`core/host/searchenginelist/SearchEngineListModel.kt:35`，文件 62 行 —— 引擎列表状态机输入事件封闭集合。 视觉层只把用户操作翻译成这些事件；启用  排序  选中规则全部收口在 [SearchEngineListH
- `SearchEngineListStats` data class，`core/host/searchenginelist/SearchEngineListStats.kt:15`，文件 77 行 —— 引擎列表状态机只读累计统计：事件总数、被拒数、非法数、稳定排序数、兜底数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开
- `SearchEngineListStatsRecorder` class，`core/host/searchenginelist/SearchEngineListStats.kt:40`，文件 77 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
