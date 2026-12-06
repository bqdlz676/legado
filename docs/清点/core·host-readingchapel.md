# core / host/readingchapel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingchapelHost` class，`core/host/readingchapel/ReadingchapelHost.kt:23`，文件 258 行 —— 阅读小堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，堂高  窗比钳制、 静穆折算与炫光判定收口在本类，接线侧只能发事件不
- `ChapelSpec` data class，`core/host/readingchapel/ReadingchapelModel.kt:14`，文件 73 行 —— 小堂规格（不可变，外部只读）。 @property naveHeightDp 堂高（dp），钳到 [600, 2400]（判据①）。 @pr
- `ChapelState` data class，`core/host/readingchapel/ReadingchapelModel.kt:26`，文件 73 行 —— 小堂状态快照（不可变，外部只读）。 @property spec 当前小堂规格；未设堂高时高恒 0、窗比恒 0（判据⑥ Empty 口径）。
- `ReadingchapelEvent` sealed interface，`core/host/readingchapel/ReadingchapelModel.kt:33`，文件 73 行 —— 事件封闭集合：小堂发动作，堂高  窗比规则收口在 [ReadingchapelHost]。 *
- `ReadingchapelMark` enum class，`core/host/readingchapel/ReadingchapelModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  炫光  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingchapelStage` enum class，`core/host/readingchapel/ReadingchapelModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dazzled） Empty（未设堂高） Failed。 *
- `ReadingchapelStats` data class，`core/host/readingchapel/ReadingchapelStats.kt:12`，文件 36 行 —— 阅读小堂统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
