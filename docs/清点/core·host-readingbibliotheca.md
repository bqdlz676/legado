# core / host/readingbibliotheca 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingbibliothecaHost` class，`core/host/readingbibliotheca/ReadingbibliothecaHost.kt:17`，文件 247 行 —— 阅读书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊架  册数钳制、 索书效率折算与混乱判定收口在本类，接线侧只能发事
- `BibliothecaSpec` data class，`core/host/readingbibliotheca/ReadingbibliothecaModel.kt:14`，文件 73 行 ⚠同名2处 —— 阅读书库规格（不可变，外部只读）。 @property shelfRunM 廊架总长（米），钳到 [10, 300]（判据①）。 @prop
- `BibliothecaState` data class，`core/host/readingbibliotheca/ReadingbibliothecaModel.kt:26`，文件 73 行 ⚠同名2处 —— 阅读书库状态快照（不可变，外部只读）。 @property spec 当前规格；未设廊架时廊架恒取下限、册数恒取下限（判据⑥ Empty 口
- `ReadingbibliothecaEvent` sealed interface，`core/host/readingbibliotheca/ReadingbibliothecaModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读书库发动作，廊架  册数规则收口在 [ReadingbibliothecaHost]。 *
- `ReadingbibliothecaMark` enum class，`core/host/readingbibliotheca/ReadingbibliothecaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  混乱  同参幂等  空态拒入  预留非法收口。 *
- `ReadingbibliothecaStage` enum class，`core/host/readingbibliotheca/ReadingbibliothecaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  disordered） Empty（未设廊架） Failed。 *
- `ReadingbibliothecaStats` data class，`core/host/readingbibliotheca/ReadingbibliothecaStats.kt:12`，文件 36 行 —— 阅读书库统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
