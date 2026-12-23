# core / host/inkmadder 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkmadderHost` class，`core/host/inkmadder/InkmadderHost.kt:23`，文件 257 行 —— 茜草墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，根龄  遍数钳制、 红调纯度折算与发暗判定收口在本类，接线侧只能发事件
- `MadderSpec` data class，`core/host/inkmadder/InkmadderModel.kt:14`，文件 73 行 —— 茜草墨规格（不可变，外部只读）。 @property rootAgeYears 根龄（年），钳到 [1, 15]（判据①）。 @proper
- `MadderState` data class，`core/host/inkmadder/InkmadderModel.kt:26`，文件 73 行 —— 茜草墨状态快照（不可变，外部只读）。 @property spec 当前茜草墨规格；未设根龄时根龄恒下限 1、遍数恒下限 1（判据⑥ Emp
- `InkmadderEvent` sealed interface，`core/host/inkmadder/InkmadderModel.kt:33`，文件 73 行 —— 事件封闭集合：茜草墨发动作，根龄  遍数规则收口在 [InkmadderHost]。 *
- `InkmadderMark` enum class，`core/host/inkmadder/InkmadderModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkmadderStage` enum class，`core/host/inkmadder/InkmadderModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  darkened） Empty（未设根龄） Failed。 *
- `InkmadderStats` data class，`core/host/inkmadder/InkmadderStats.kt:12`，文件 36 行 —— 茜草墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
