# core / host/readingcurio 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcurioHost` class，`core/host/readingcurio/ReadingcurioHost.kt:17`，文件 247 行 —— 阅读珍玩柜状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格架数  射灯数钳制、 赏玩聚焦折算与过曝判定收口在本类，接线侧只
- `CurioSpec` data class，`core/host/readingcurio/ReadingcurioModel.kt:14`，文件 73 行 —— 阅读珍玩柜规格（不可变，外部只读）。 @property shelfCount 格架数，钳到 [1, 20]（判据①）。 @property
- `CurioState` data class，`core/host/readingcurio/ReadingcurioModel.kt:26`，文件 73 行 —— 阅读珍玩柜状态快照（不可变，外部只读）。 @property spec 当前规格；未设格架时格架数恒 1、射灯数恒 0（判据⑥ Empty 
- `ReadingcurioEvent` sealed interface，`core/host/readingcurio/ReadingcurioModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读珍玩柜发动作，格架数  射灯数规则收口在 [ReadingcurioHost]。 *
- `ReadingcurioMark` enum class，`core/host/readingcurio/ReadingcurioModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  过曝  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcurioStage` enum class，`core/host/readingcurio/ReadingcurioModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overexposed） Empty（未设格架） Failed。 *
- `ReadingcurioStats` data class，`core/host/readingcurio/ReadingcurioStats.kt:12`，文件 36 行 —— 阅读珍玩柜统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
