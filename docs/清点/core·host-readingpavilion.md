# core / host/readingpavilion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpavilionHost` class，`core/host/readingpavilion/ReadingpavilionHost.kt:24`，文件 252 行 —— 阅读亭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，跨度  立柱数钳制、 遮蔽率折算与漏风判定收口在本类，接线侧只能发事件
- `PavilionSpec` data class，`core/host/readingpavilion/ReadingpavilionModel.kt:14`，文件 73 行 —— 阅读亭规格（不可变，外部只读）。 @property spanDp 亭顶跨度（dp），钳到 [300, 1200]（判据①）。 @prope
- `PavilionState` data class，`core/host/readingpavilion/ReadingpavilionModel.kt:26`，文件 73 行 —— 阅读亭状态快照（不可变，外部只读）。 @property spec 当前阅读亭规格；未设跨度时跨度恒 0、立柱数 1（判据⑥ Empty 口
- `ReadingpavilionEvent` sealed interface，`core/host/readingpavilion/ReadingpavilionModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读亭发动作，跨度  立柱数规则收口在 [ReadingpavilionHost]。 *
- `ReadingpavilionMark` enum class，`core/host/readingpavilion/ReadingpavilionModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  亭漏风  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpavilionStage` enum class，`core/host/readingpavilion/ReadingpavilionModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  leaky） Empty（未设跨度） Failed。 *
- `ReadingpavilionStats` data class，`core/host/readingpavilion/ReadingpavilionStats.kt:12`，文件 36 行 —— 阅读亭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
