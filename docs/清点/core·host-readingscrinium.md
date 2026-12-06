# core / host/readingscrinium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingscriniumHost` class，`core/host/readingscrinium/ReadingscriniumHost.kt:27`，文件 259 行 —— 阅读卷轴匣状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格宽  卷轴数钳制、 顺手度折算与挤压判定收口在本类，接线侧只能发
- `ScriniumSpec` data class，`core/host/readingscrinium/ReadingscriniumModel.kt:14`，文件 73 行 ⚠同名2处 —— 阅读卷轴匣规格（不可变，外部只读）。 @property slotWidthMm 格位宽度（毫米），钳到 [60, 600]（判据①）。 @
- `ScriniumState` data class，`core/host/readingscrinium/ReadingscriniumModel.kt:26`，文件 73 行 ⚠同名2处 —— 阅读卷轴匣状态快照（不可变，外部只读）。 @property spec 当前卷轴匣规格；未设格宽时宽度恒下限 60、卷轴数恒下限 1（判据⑥
- `ReadingscriniumEvent` sealed interface，`core/host/readingscrinium/ReadingscriniumModel.kt:33`，文件 73 行 —— 事件封闭集合：卷轴匣发动作，格宽  卷轴数规则收口在 [ReadingscriniumHost]。 *
- `ReadingscriniumMark` enum class，`core/host/readingscrinium/ReadingscriniumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  挤压  同参幂等  空态拒入  非法输入进 Failed。 *
- `ReadingscriniumStage` enum class，`core/host/readingscrinium/ReadingscriniumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  squeezed） Empty（未设格宽） Failed。 *
- `ReadingscriniumStats` data class，`core/host/readingscrinium/ReadingscriniumStats.kt:13`，文件 39 行 —— 阅读卷轴匣统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
