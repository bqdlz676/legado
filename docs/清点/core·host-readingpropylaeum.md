# core / host/readingpropylaeum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpropylaeumHost` class，`core/host/readingpropylaeum/ReadingpropylaeumHost.kt:17`，文件 245 行 —— 阅读门廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数  进深钳制、 仪式感折算与遮光判定收口在本类，接线侧只能发事件
- `PropylaeumSpec` data class，`core/host/readingpropylaeum/ReadingpropylaeumModel.kt:14`，文件 73 行 —— 门廊规格（不可变，外部只读）。 @property columnCount 柱数，钳到 [2, 12]（判据①）。 @property de
- `PropylaeumState` data class，`core/host/readingpropylaeum/ReadingpropylaeumModel.kt:26`，文件 73 行 —— 门廊状态快照（不可变，外部只读）。 @property spec 当前门廊规格；未设柱数时柱数恒 0、进深 0（判据⑥ Empty 口径）。
- `ReadingpropylaeumEvent` sealed interface，`core/host/readingpropylaeum/ReadingpropylaeumModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读门廊发动作，仪式感规则收口在 [ReadingpropylaeumHost]。 *
- `ReadingpropylaeumMark` enum class，`core/host/readingpropylaeum/ReadingpropylaeumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  遮光  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpropylaeumStage` enum class，`core/host/readingpropylaeum/ReadingpropylaeumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  shadowed） Empty（未设柱数） Failed。 *
- `ReadingpropylaeumStats` data class，`core/host/readingpropylaeum/ReadingpropylaeumStats.kt:12`，文件 36 行 —— 阅读门廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
