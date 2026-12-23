# core / host/readingpinacotheca2 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 7 个。

- `ReadingpinacothecaHost` class，`core/host/readingpinacotheca2/ReadingpinacothecaHost.kt:8`，文件 79 行 ⚠同名2处 —— 画廊 Host：用途为接收 [ReadingpinacothecaEvent]，收口规格校验、挂画数钳制、阈值判定与四态迁移； 适用条件：纯
- `PinacothecaSpec` data class，`core/host/readingpinacotheca2/ReadingpinacothecaModel.kt:14`，文件 63 行 ⚠同名2处 —— 画廊规格（不可变，外部只读）。 @property wallCount 展墙数量，判据① 钳在 [1,40]。 @property ligh
- `ReadingpinacothecaStage` enum class，`core/host/readingpinacotheca2/ReadingpinacothecaModel.kt:25`，文件 63 行 ⚠同名2处 —— 四态穷尽（判据⑥）：空墙 Bare  挂画中 Hanging  挂满 Full  闭馆 Closed。 *
- `ReadingpinacothecaMark` enum class，`core/host/readingpinacotheca2/ReadingpinacothecaModel.kt:28`，文件 63 行 ⚠同名2处 —— 处置标记：常规落改  同参幂等未改  复位。 *
- `PinacothecaState` data class，`core/host/readingpinacotheca2/ReadingpinacothecaModel.kt:38`，文件 63 行 ⚠同名2处 —— 画廊状态快照（不可变，外部只读）。 @property spec 当前规格。 @property hung 当前挂画数；判据③ 封顶 wal
- `ReadingpinacothecaEvent` sealed class，`core/host/readingpinacotheca2/ReadingpinacothecaModel.kt:46`，文件 63 行 ⚠同名2处 —— 事件封闭集合：动作只经 [ReadingpinacothecaHost.dispatch] 收口，规格校验与阈值判定不外泄。 *
- `ReadingpinacothecaMarkEntry` data class，`core/host/readingpinacotheca2/ReadingpinacothecaModel.kt:62`，文件 63 行 —— 本包内收口标记条目：记录某次处置的标记与备注，仅供审计快照使用。 *
- `ReadingpinacothecaStats` data class，`core/host/readingpinacotheca2/ReadingpinacothecaStats.kt:7`，文件 33 行 ⚠同名2处 —— 画廊计数统计（monoid）：用途为累计事件次数、落改次数与幂等次数；适用条件：纯 JVM，可序列化比对。 结合律：merge(a, mer
