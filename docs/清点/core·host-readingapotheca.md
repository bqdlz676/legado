# core / host/readingapotheca 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingapothecaHost` class，`core/host/readingapotheca/ReadingapothecaHost.kt:17`，文件 250 行 —— 阅读货栈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格层  箱笼钳制、 存取通顺折算与积尘判定收口在本类，接线侧只能发事
- `ApothecaSpec` data class，`core/host/readingapotheca/ReadingapothecaModel.kt:14`，文件 73 行 —— 阅读货栈规格（不可变，外部只读）。 @property binTiers 储物格层，钳到 [1, 10]（判据①）。 @property c
- `ApothecaState` data class，`core/host/readingapotheca/ReadingapothecaModel.kt:26`，文件 73 行 —— 阅读货栈状态快照（不可变，外部只读）。 @property spec 当前货栈规格；未设格层时层恒 1、箱笼恒 0（判据⑥ Empty 口径
- `ReadingapothecaEvent` sealed interface，`core/host/readingapotheca/ReadingapothecaModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读货栈发动作，存取规则收口在 [ReadingapothecaHost]。 *
- `ReadingapothecaMark` enum class，`core/host/readingapotheca/ReadingapothecaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  积尘  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingapothecaStage` enum class，`core/host/readingapotheca/ReadingapothecaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dusty） Empty（未设格层） Failed。 *
- `ReadingapothecaStats` data class，`core/host/readingapotheca/ReadingapothecaStats.kt:12`，文件 36 行 —— 阅读货栈统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
