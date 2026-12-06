# core / host/readingpinacotheca 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 7 个。

- `ReadingpinacothecaHost` class，`core/host/readingpinacotheca/ReadingpinacothecaHost.kt:23`，文件 254 行 ⚠同名2处 —— 阅读图画陈列廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，画框数  顶灯排数钳制、 动线顺畅度折算与眩光判定收口在本类，
- `PinacothecaSpec` data class，`core/host/readingpinacotheca/ReadingpinacothecaModel.kt:14`，文件 73 行 ⚠同名2处 —— 陈列廊规格（不可变，外部只读）。 @property frameCount 画框数，钳到 [4, 120]（判据①）。 @property 
- `PinacothecaState` data class，`core/host/readingpinacotheca/ReadingpinacothecaModel.kt:26`，文件 73 行 ⚠同名2处 —— 陈列廊状态快照（不可变，外部只读）。 @property spec 当前陈列廊规格；未设画框时画框数恒 4、顶灯排数恒 1（判据⑥ Empt
- `ReadingpinacothecaEvent` sealed interface，`core/host/readingpinacotheca/ReadingpinacothecaModel.kt:33`，文件 73 行 ⚠同名2处 —— 事件封闭集合：观览侧发动作，画框数  顶灯排数规则收口在 [ReadingpinacothecaHost]。 *
- `ReadingpinacothecaMark` enum class，`core/host/readingpinacotheca/ReadingpinacothecaModel.kt:46`，文件 73 行 ⚠同名2处 —— 本包内收口标记：常规接受  越界钳制  眩光  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpinacothecaStage` enum class，`core/host/readingpinacotheca/ReadingpinacothecaModel.kt:67`，文件 73 行 ⚠同名2处 —— 宿主四态：Ready  Degraded（有 clamped  glaring） Empty（未设画框） Failed。 *
- `ReadingpinacothecaStats` data class，`core/host/readingpinacotheca/ReadingpinacothecaStats.kt:12`，文件 36 行 ⚠同名2处 —— 阅读图画陈列廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snap
