# core / host/readingmirror 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingmirrorHost` class，`core/host/readingmirror/ReadingmirrorHost.kt:23`，文件 187 行 —— 阅读镜双镜视图状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，页距  字号 钳制与镜位可见性收口在本类，接线侧只能发事件不能
- `MirrorSpec` data class，`core/host/readingmirror/ReadingmirrorModel.kt:14`，文件 70 行 —— 阅读镜规格（不可变，外部只读）。 @property pageGap 左右两镜对照的页距，钳到 [1, 5]（判据①）；未设页距时为 0。 
- `MirrorState` data class，`core/host/readingmirror/ReadingmirrorModel.kt:26`，文件 70 行 —— 阅读镜状态快照（不可变，外部只读）。 @property spec 当前钳制后的规格。 @property leftVisible 左镜是否
- `ReadingmirrorEvent` sealed interface，`core/host/readingmirror/ReadingmirrorModel.kt:33`，文件 70 行 —— 事件封闭集合：阅读侧发动作，钳制与可见性规则收口在 [ReadingmirrorHost]。 *
- `ReadingmirrorMark` enum class，`core/host/readingmirror/ReadingmirrorModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  越界钳制  左镜隐藏  空态拒入  非有限输入进 Failed。 *
- `ReadingmirrorStage` enum class，`core/host/readingmirror/ReadingmirrorModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  hidden） Empty（未设页距） Failed。 *
- `ReadingmirrorStats` data class，`core/host/readingmirror/ReadingmirrorStats.kt:12`，文件 34 行 —— 阅读镜统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
