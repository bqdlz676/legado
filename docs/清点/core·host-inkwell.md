# core / host/inkwell 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkwellHost` class，`core/host/inkwell/InkwellHost.kt:22`，文件 215 行 —— 墨池状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，消耗与补水规则收口在 本类，接线侧只能发事件不能就地改状态；适用条件：不
- `WellSpec` data class，`core/host/inkwell/InkwellModel.kt:14`，文件 74 行 —— 墨量规格（不可变，外部只读）。 @property level 当前墨量 ml，钳到 [0, capacityMl]（判据③）。 @prop
- `InkwellState` data class，`core/host/inkwell/InkwellModel.kt:25`，文件 74 行 —— 墨池状态快照（不可变，外部只读）。 @property spec 当前墨量规格。 @property dryWarn 墨量低于容量 15% 
- `InkwellEvent` sealed interface，`core/host/inkwell/InkwellModel.kt:31`，文件 74 行 —— 事件封闭集合：书写  批注侧发动作，消耗与补水规则收口在 [InkwellHost]。 *
- `InkwellMark` enum class，`core/host/inkwell/InkwellModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  余量不足  补水溢出  空态拒入  非有限输入进 Failed。 *
- `InkwellStage` enum class，`core/host/inkwell/InkwellModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  starved  overflow） Empty（未设容量） Failed。
- `InkwellStats` data class，`core/host/inkwell/InkwellStats.kt:12`，文件 38 行 —— 墨池统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
