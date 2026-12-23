# core / host/readingephebeum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingephebeumHost` class，`core/host/readingephebeum/ReadingephebeumHost.kt:17`，文件 245 行 —— 练技厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，练习位钳制、 研习强度折算与过载判定收口在本类，接线侧只能发事件不能就
- `EphebeumSpec` data class，`core/host/readingephebeum/ReadingephebeumModel.kt:14`，文件 73 行 —— 练技厅规格（不可变，外部只读）。 @property stations 练习位，钳到 [1, 48]（判据①）。 @property dri
- `EphebeumState` data class，`core/host/readingephebeum/ReadingephebeumModel.kt:26`，文件 73 行 —— 练技厅状态快照（不可变，外部只读）。 @property spec 当前练技厅规格；未设练习位时恒 0  0（判据⑥ Empty 口径）。 
- `ReadingephebeumEvent` sealed interface，`core/host/readingephebeum/ReadingephebeumModel.kt:33`，文件 73 行 —— 事件封闭集合：练技厅动作，研习强度与过载规则收口在 [ReadingephebeumHost]。 *
- `ReadingephebeumMark` enum class，`core/host/readingephebeum/ReadingephebeumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  过载  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingephebeumStage` enum class，`core/host/readingephebeum/ReadingephebeumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overloaded） Empty（未设练习位） Failed。 *
- `ReadingephebeumStats` data class，`core/host/readingephebeum/ReadingephebeumStats.kt:12`，文件 36 行 —— 练技厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
