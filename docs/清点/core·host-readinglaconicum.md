# core / host/readinglaconicum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinglaconicumHost` class，`core/host/readinglaconicum/ReadinglaconicumHost.kt:26`，文件 226 行 —— 阅读干蒸室状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，干燥度  焦脆公式与钳制回落规则收口在本类， 接线侧只能发事件
- `LaconicumSpec` data class，`core/host/readinglaconicum/ReadinglaconicumModel.kt:16`，文件 76 行 —— 干蒸室规格（不可变，外部只读）。 @property chamberTempC 室温（℃），钳到 [20, 120]，越界计 clamped
- `LaconicumState` data class，`core/host/readinglaconicum/ReadinglaconicumModel.kt:28`，文件 76 行 —— 干蒸室状态快照（不可变，外部只读）。 @property spec 当前室温与热源数；未设室温时为 Empty（判据⑥）。 @propert
- `ReadinglaconicumEvent` sealed interface，`core/host/readinglaconicum/ReadinglaconicumModel.kt:35`，文件 76 行 —— 事件封闭集合：设室温  设热源数  复位；钳制、焦脆与幂等规则收口在 [ReadinglaconicumHost]。 *
- `ReadinglaconicumMark` enum class，`core/host/readinglaconicum/ReadinglaconicumModel.kt:48`，文件 76 行 —— 本包内收口标记：常规接受  室温或热源数钳制  焦脆触发  连续相同幂等  拒入  非法输入。 *
- `ReadinglaconicumStage` enum class，`core/host/readinglaconicum/ReadinglaconicumModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  brittle） Empty（未设室温） Failed。 *
- `ReadinglaconicumStats` data class，`core/host/readinglaconicum/ReadinglaconicumStats.kt:14`，文件 40 行 —— 阅读干蒸室统计只读快照。 为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；适用条件：后续壳层 接线观测打点只消费 [snaps
