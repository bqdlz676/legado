# core / host/readingchartophylax 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingchartophylaxHost` class，`core/host/readingchartophylax/ReadingchartophylaxHost.kt:20`，文件 251 行 —— 阅读典籍掌守处状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，函匣钳制、 权限层级折算与滞办判定收口在本类，接线侧只能发事件
- `ChartophylaxSpec` data class，`core/host/readingchartophylax/ReadingchartophylaxModel.kt:14`，文件 73 行 —— 掌守规格（不可变，外部只读）。 @property capsaCount 函匣数，钳到 [1, 60]（判据①）。 @property se
- `ChartophylaxState` data class，`core/host/readingchartophylax/ReadingchartophylaxModel.kt:26`，文件 73 行 —— 掌守状态快照（不可变，外部只读）。 @property spec 当前掌守规格；未设函匣数时函匣恒 0、印级 0（判据⑥ Empty 口径）
- `ReadingchartophylaxEvent` sealed interface，`core/host/readingchartophylax/ReadingchartophylaxModel.kt:33`，文件 73 行 —— 事件封闭集合：典籍掌守处发动作，掌守规则收口在 [ReadingchartophylaxHost]。 *
- `ReadingchartophylaxMark` enum class，`core/host/readingchartophylax/ReadingchartophylaxModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  滞办  同参幂等  空态拒入  异常输入进 Failed。 *
- `ReadingchartophylaxStage` enum class，`core/host/readingchartophylax/ReadingchartophylaxModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  pending） Empty（未设函匣） Failed（保留终态）。 *
- `ReadingchartophylaxStats` data class，`core/host/readingchartophylax/ReadingchartophylaxStats.kt:12`，文件 36 行 —— 阅读典籍掌守处统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snap
