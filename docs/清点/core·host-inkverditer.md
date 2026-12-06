# core / host/inkverditer 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkverditerHost` class，`core/host/inkverditer/InkverditerHost.kt:23`，文件 254 行 —— 铜绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，碳酸铜  胶量钳制、 青绿沉着折算与起霜判定收口在本类，接线侧只能发事
- `VerditerSpec` data class，`core/host/inkverditer/InkverditerModel.kt:14`，文件 73 行 —— 铜绿墨规格（不可变，外部只读）。 @property carbonateRatio 碱式碳酸铜比例，钳到 [0, 1]（判据①）。 @pro
- `VerditerState` data class，`core/host/inkverditer/InkverditerModel.kt:26`，文件 73 行 —— 铜绿墨状态快照（不可变，外部只读）。 @property spec 当前铜绿墨规格；未设碳酸铜时两比例恒 0（判据⑥ Empty 口径）。 
- `InkverditerEvent` sealed interface，`core/host/inkverditer/InkverditerModel.kt:33`，文件 73 行 —— 事件封闭集合：铜绿墨发动作，碳酸铜  胶量规则收口在 [InkverditerHost]。 *
- `InkverditerMark` enum class，`core/host/inkverditer/InkverditerModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  起霜  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkverditerStage` enum class，`core/host/inkverditer/InkverditerModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  bloomed） Empty（未设碳酸铜） Failed。 *
- `InkverditerStats` data class，`core/host/inkverditer/InkverditerStats.kt:12`，文件 36 行 —— 铜绿墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
