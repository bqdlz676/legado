# core / host/readingatrium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingatriumHost` class，`core/host/readingatrium/ReadingatriumHost.kt:23`，文件 259 行 —— 阅读中庭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，面积  天窗比钳制、 采光通量折算与幽暗判定收口在本类，接线侧只能发
- `AtriumSpec` data class，`core/host/readingatrium/ReadingatriumModel.kt:14`，文件 73 行 ⚠同名2处 —— 中庭规格（不可变，外部只读）。 @property atriumAreaDp2 中庭面积（dp²），钳到 [10000, 400000]（判
- `AtriumState` data class，`core/host/readingatrium/ReadingatriumModel.kt:26`，文件 73 行 ⚠同名2处 —— 中庭状态快照（不可变，外部只读）。 @property spec 当前中庭规格；未设面积时面积恒 0、天窗比 0（判据⑥ Empty 口径）
- `ReadingatriumEvent` sealed interface，`core/host/readingatrium/ReadingatriumModel.kt:33`，文件 73 行 —— 事件封闭集合：中庭发动作，面积  天窗比规则收口在 [ReadingatriumHost]。 *
- `ReadingatriumMark` enum class，`core/host/readingatrium/ReadingatriumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  幽暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingatriumStage` enum class，`core/host/readingatrium/ReadingatriumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  gloom） Empty（未设面积） Failed。 *
- `ReadingatriumStats` data class，`core/host/readingatrium/ReadingatriumStats.kt:12`，文件 36 行 —— 阅读中庭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
