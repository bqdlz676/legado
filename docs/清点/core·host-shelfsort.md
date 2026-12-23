# core / host/shelfsort 类清单（机检）

类 12 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `SortHostState` sealed interface，`core/host/shelfsort/ShelfSortHost.kt:15`，文件 234 行 —— 排序态显式四态：Ready  Degraded  Empty  Failed。 Degraded = 当前键位上存在缺失字段的书；缺失书排末
- `SortMark` enum class，`core/host/shelfsort/ShelfSortHost.kt:48`，文件 234 行 —— 回执标记：OK 通过；CLAMPED 有进度越界被钳制；INVALID 终端态驳回。 *
- `SortResult` data class，`core/host/shelfsort/ShelfSortHost.kt:62`，文件 234 行 —— 排序状态机回执。 @param state 迁移后的排序态 @param mark 判定标记 @param reason 拦截原因；正常通过
- `Indexed` private data class，`core/host/shelfsort/ShelfSortHost.kt:69`，文件 234 行 —— 带原始下标的排序项：等值元素按下标次序兜底，保证稳定排序。 *
- `ShelfSortHost` class，`core/host/shelfsort/ShelfSortHost.kt:83`，文件 234 行 —— 书架排序状态机（纯 JVM，无渲染）。 迁移口径： - 稳定排序：等值元素保持输入序；次序键为原始下标，不依赖 sortBy 稳定性。 - 
- `SortKey` enum class，`core/host/shelfsort/ShelfSortModel.kt:8`，文件 72 行 ⚠同名2处 —— 排序键位：书名  最近阅读  阅读进度  体积。 键位收口在功能侧；视觉层只发 [SortEvent.SetKey]，不得自行拼比较规则。
- `SortOrder` enum class，`core/host/shelfsort/ShelfSortModel.kt:17`，文件 72 行 —— 排序方向：升序  降序；缺失字段永远排末尾，不受方向影响。 *
- `SortableBook` data class，`core/host/shelfsort/ShelfSortModel.kt:32`，文件 72 行 —— 可排序书架记录（排序状态机输入）。 @param id 书唯一标识 @param name 书名；NAME 键按 code point 逐字
- `SortState` data class，`core/host/shelfsort/ShelfSortModel.kt:41`，文件 72 行 —— 当前排序配置：键位 + 方向，不可变快照片段。 *
- `SortEvent` sealed interface，`core/host/shelfsort/ShelfSortModel.kt:49`，文件 72 行 —— 排序状态机输入事件封闭集合。
- `ShelfSortStats` data class，`core/host/shelfsort/ShelfSortStats.kt:12`，文件 73 行 —— 排序状态机只读累计统计：事件总数、被拒数、非法数、钳制数、降级数。 @param events 进入状态机的事件总数 @param reje
- `ShelfSortStatsRecorder` class，`core/host/shelfsort/ShelfSortStats.kt:37`，文件 73 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外。 *
