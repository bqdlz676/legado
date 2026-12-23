# core / host/readingapron 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingapronHost` class，`core/host/readingapron/ReadingapronHost.kt:23`，文件 250 行 —— 阅读围裙台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，台深  台沿高钳制与 屈背判定收口在本类，接线侧只能发事件不能就地
- `ApronSpec` data class，`core/host/readingapron/ReadingapronModel.kt:14`，文件 70 行 —— 围裙台规格（不可变，外部只读）。 @property counterDepthMm 台面深（mm），钳到 [300, 900]，越界计 cl
- `ApronState` data class，`core/host/readingapron/ReadingapronModel.kt:26`，文件 70 行 —— 围裙台状态快照（不可变，外部只读）。 @property spec 当前围裙台规格。 @property support 伏案支撑 = mi
- `ReadingapronEvent` sealed interface，`core/host/readingapron/ReadingapronModel.kt:33`，文件 70 行 —— 事件封闭集合：书案侧发动作，台深  台沿高钳制与屈背判定规则收口在 [ReadingapronHost]。 *
- `ReadingapronMark` enum class，`core/host/readingapron/ReadingapronModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  屈背  空态或 Failed 拒入  重复幂等。 *
- `ReadingapronStage` enum class，`core/host/readingapron/ReadingapronModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  stooping） Empty（未设台深） Failed。 *
- `ReadingapronStats` data class，`core/host/readingapron/ReadingapronStats.kt:11`，文件 35 行 —— 阅读围裙台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
