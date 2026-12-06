# core / host/readingambulatory 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingambulatoryHost` class，`core/host/readingambulatory/ReadingambulatoryHost.kt:23`，文件 257 行 —— 回廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拱跨  路径钳制、 顺畅折算与迷向判定收口在本类，接线侧只能发事件不能就
- `AmbulatorySpec` data class，`core/host/readingambulatory/ReadingambulatoryModel.kt:14`，文件 73 行 —— 回廊规格（不可变，外部只读）。 @property vaultBays 拱跨数，钳到 [4, 64]（判据①）。 @property pat
- `AmbulatoryState` data class，`core/host/readingambulatory/ReadingambulatoryModel.kt:26`，文件 73 行 —— 回廊状态快照（不可变，外部只读）。 @property spec 当前回廊规格；未设拱跨时拱跨恒 4、路径长恒 10（判据⑥ Empty 口
- `ReadingambulatoryEvent` sealed interface，`core/host/readingambulatory/ReadingambulatoryModel.kt:33`，文件 73 行 —— 事件封闭集合：回廊发动作，顺畅规则收口在 [ReadingambulatoryHost]。 *
- `ReadingambulatoryMark` enum class，`core/host/readingambulatory/ReadingambulatoryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  迷向  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingambulatoryStage` enum class，`core/host/readingambulatory/ReadingambulatoryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  disoriented） Empty（未设拱跨） Failed。 *
- `ReadingambulatoryStats` data class，`core/host/readingambulatory/ReadingambulatoryStats.kt:12`，文件 36 行 —— 回廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
