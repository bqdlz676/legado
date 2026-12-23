# core / host/shelfarchivolt 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfarchivoltHost` class，`core/host/shelfarchivolt/ShelfarchivoltHost.kt:23`，文件 254 行 —— 拱缘线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，道数  拱心角钳制、 层次折算与塌陷判定收口在本类，接线侧只能发事件不
- `ArchivoltSpec` data class，`core/host/shelfarchivolt/ShelfarchivoltModel.kt:14`，文件 73 行 —— 拱缘线规格（不可变，外部只读）。 @property bandCount 线脚道数，钳到 [1, 8]（判据①）。 @property sp
- `ArchivoltState` data class，`core/host/shelfarchivolt/ShelfarchivoltModel.kt:26`，文件 73 行 —— 拱缘线状态快照（不可变，外部只读）。 @property spec 当前拱缘线规格；未设道数时道数恒 1、拱心角恒 0（判据⑥ Empty 
- `ShelfarchivoltEvent` sealed interface，`core/host/shelfarchivolt/ShelfarchivoltModel.kt:33`，文件 73 行 —— 事件封闭集合：拱缘线发动作，层次规则收口在 [ShelfarchivoltHost]。 *
- `ShelfarchivoltMark` enum class，`core/host/shelfarchivolt/ShelfarchivoltModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  塌陷  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfarchivoltStage` enum class，`core/host/shelfarchivolt/ShelfarchivoltModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sunken） Empty（未设道数） Failed。 *
- `ShelfarchivoltStats` data class，`core/host/shelfarchivolt/ShelfarchivoltStats.kt:12`，文件 36 行 —— 拱缘线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
