# core / host/readingverge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingvergeHost` class，`core/host/readingverge/ReadingvergeHost.kt:23`，文件 203 行 —— 边缘标记状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，页高钳制  溢出判定 规则收口在本类，接线侧只能发事件不能就地改状态
- `VergeSpec` data class，`core/host/readingverge/ReadingvergeModel.kt:14`，文件 61 行 ⚠同名2处 —— 边缘标记规格（不可变，外部只读）。 @property noteCount 批注数量；≤ 0 不画边缘标记，落 Empty（判据①⑥）。 @
- `VergeState` data class，`core/host/readingverge/ReadingvergeModel.kt:26`，文件 61 行 ⚠同名2处 —— 边缘标记状态快照（不可变，外部只读）。 @property spec 当前规格；无批注时为 Empty（判据⑥）。 @property ti
- `ReadingvergeEvent` sealed interface，`core/host/readingverge/ReadingvergeModel.kt:33`，文件 61 行 —— 事件封闭集合：边缘标记发动作，高度钳制  溢出判定规则收口在 [ReadingvergeHost]。 *
- `ReadingvergeMark` enum class，`core/host/readingverge/ReadingvergeModel.kt:46`，文件 61 行 —— 本包内收口标记：常规接受  高度钳制  拒入  标记溢出  同值幂等。 *
- `ReadingvergeStage` enum class，`core/host/readingverge/ReadingvergeModel.kt:55`，文件 61 行 —— 宿主四态：Ready  Degraded（有 clamped  overflow） Empty（无批注） Failed。 *
- `ReadingvergeStats` data class，`core/host/readingverge/ReadingvergeStats.kt:12`，文件 36 行 —— 边缘标记统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
