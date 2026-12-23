# core / host/shelfemptyfill 类清单（机检）

类 11 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ShelfEmptyFillResult` data class，`core/host/shelfemptyfill/ShelfEmptyFillHost.kt:19`，文件 170 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的空态快照 @param mark 判定标
- `BuiltIn` private data class，`core/host/shelfemptyfill/ShelfEmptyFillHost.kt:26`，文件 170 行 —— 内置兜底文案条目：标题 + 正文 + 按钮标签；全部写死，不读外部资源。 *
- `ShelfEmptyFillHost` class，`core/host/shelfemptyfill/ShelfEmptyFillHost.kt:45`，文件 170 行 —— 书架空态状态机（纯 JVM，无渲染、无系统时钟）。 迁移口径： - 五种原因各配一套内置文案；按钮标签仅断网  扫描失败为「重试」，其余为 
- `EmptyReason` enum class，`core/host/shelfemptyfill/ShelfEmptyFillModel.kt:9`，文件 90 行 ⚠同名2处 —— 书架空态五种原因：无书  加载中  断网  扫描失败  筛选无结果。 为什么枚举收口在功能侧：视觉层只按原因取内置兜底文案，不允许自行拼装空
- `EmptyHint` data class，`core/host/shelfemptyfill/ShelfEmptyFillModel.kt:26`，文件 90 行 —— 空态展示文案：原因 + 标题 + 正文 + 可操作按钮标签。 @param reason 生成本条文案的原因；兜底回落时记录实际采用的原因 
- `EmptyState` data class，`core/host/shelfemptyfill/ShelfEmptyFillModel.kt:40`，文件 90 行 —— 空态只读快照：当前原因、展示文案、累计重试次数。 @param reason 当前空态原因；null 表示尚未设定原因（初始态  Clear
- `ShelfEmptyFillEvent` sealed interface，`core/host/shelfemptyfill/ShelfEmptyFillModel.kt:52`，文件 90 行 —— 空态状态机输入事件封闭集合。 视觉层只把用户操作与链路状态翻译成这些事件；迁移规则全部收口在 [ShelfEmptyFillHost]，外部
- `ShelfEmptyFillMark` enum class，`core/host/shelfemptyfill/ShelfEmptyFillModel.kt:75`，文件 90 行 —— 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截。 *
- `ShelfEmptyFillStage` enum class，`core/host/shelfemptyfill/ShelfEmptyFillModel.kt:83`，文件 90 行 —— 宿主显式四态：Ready  Degraded  Empty  Failed。 *
- `ShelfEmptyFillStats` data class，`core/host/shelfemptyfill/ShelfEmptyFillStats.kt:15`，文件 76 行 —— 空态状态机只读累计统计：事件总数、被拒数、非法数、钳制数、升级数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开， 避免
- `ShelfEmptyFillStatsRecorder` class，`core/host/shelfemptyfill/ShelfEmptyFillStats.kt:40`，文件 76 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
