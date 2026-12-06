# core / host/readingbarrow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingbarrowHost` class，`core/host/readingbarrow/ReadingbarrowHost.kt:23`，文件 256 行 —— 阅读书车状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，载书数与轮径钳制、 阻力折算与加轮判定收口在本类，接线侧只能发事件不
- `BarrowSpec` data class，`core/host/readingbarrow/ReadingbarrowModel.kt:14`，文件 73 行 —— 书车规格（不可变，外部只读）。 @property loadCount 载书数，钳到 [0, 120]（判据①）。 @property wh
- `BarrowState` data class，`core/host/readingbarrow/ReadingbarrowModel.kt:26`，文件 73 行 —— 书车状态快照（不可变，外部只读）。 @property spec 当前书车规格；未设书数时载书数 0、轮径 0（判据⑥ Empty 口径）。
- `ReadingbarrowEvent` sealed interface，`core/host/readingbarrow/ReadingbarrowModel.kt:33`，文件 73 行 —— 事件封闭集合：书车侧发动作，阻力规则收口在 [ReadingbarrowHost]。 *
- `ReadingbarrowMark` enum class，`core/host/readingbarrow/ReadingbarrowModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需加轮  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingbarrowStage` enum class，`core/host/readingbarrow/ReadingbarrowModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needsWheel） Empty（未设书数） Failed。 *
- `ReadingbarrowStats` data class，`core/host/readingbarrow/ReadingbarrowStats.kt:12`，文件 36 行 —— 阅读书车统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
