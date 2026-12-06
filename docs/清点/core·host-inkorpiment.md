# core / host/inkorpiment 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkorpimentHost` class，`core/host/inkorpiment/InkorpimentHost.kt:17`，文件 249 行 —— 雌黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雌黄钳制、 藤黄调折算与絮凝判定收口在本类，接线侧只能发事件不能就地改
- `OrpimentSpec` data class，`core/host/inkorpiment/InkorpimentModel.kt:14`，文件 73 行 ⚠同名2处 —— 雌黄墨规格（不可变，外部只读）。 @property orpimentG 雌黄量（g），钳到 [0, 60]（判据①）。 @property
- `OrpimentState` data class，`core/host/inkorpiment/InkorpimentModel.kt:26`，文件 73 行 ⚠同名2处 —— 雌黄墨状态快照（不可变，外部只读）。 @property spec 当前雌黄墨规格；未设雌黄量时雌黄 0、胶比重 0（判据⑥ Empty 口
- `InkorpimentEvent` sealed interface，`core/host/inkorpiment/InkorpimentModel.kt:33`，文件 73 行 —— 事件封闭集合：雌黄墨发动作，藤黄调规则收口在 [InkorpimentHost]。 *
- `InkorpimentMark` enum class，`core/host/inkorpiment/InkorpimentModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  絮凝  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkorpimentStage` enum class，`core/host/inkorpiment/InkorpimentModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  flocculent） Empty（未设雌黄） Failed。 *
- `InkorpimentStats` data class，`core/host/inkorpiment/InkorpimentStats.kt:12`，文件 36 行 —— 雌黄墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
