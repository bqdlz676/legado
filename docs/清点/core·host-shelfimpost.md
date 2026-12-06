# core / host/shelfimpost 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfimpostHost` class，`core/host/shelfimpost/ShelfimpostHost.kt:23`，文件 262 行 —— 拱基状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，宽度  矢高钳制、 承托力折算与亏卷判定收口在本类，接线侧只能发事件不能
- `ImpostSpec` data class，`core/host/shelfimpost/ShelfimpostModel.kt:14`，文件 73 行 —— 拱基规格（不可变，外部只读）。 @property bearingWidthMm 拱脚宽度（毫米），钳到 [20, 500]（判据①）。 @
- `ImpostState` data class，`core/host/shelfimpost/ShelfimpostModel.kt:26`，文件 73 行 —— 拱基状态快照（不可变，外部只读）。 @property spec 当前拱基规格；未设拱脚时宽度恒 20、矢高恒 0（判据⑥ Empty 口径
- `ShelfimpostEvent` sealed interface，`core/host/shelfimpost/ShelfimpostModel.kt:33`，文件 73 行 —— 事件封闭集合：拱基发动作，承托规则收口在 [ShelfimpostHost]。 *
- `ShelfimpostMark` enum class，`core/host/shelfimpost/ShelfimpostModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  亏卷  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfimpostStage` enum class，`core/host/shelfimpost/ShelfimpostModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  undercut） Empty（未设拱脚） Failed。 *
- `ShelfimpostStats` data class，`core/host/shelfimpost/ShelfimpostStats.kt:12`，文件 36 行 —— 拱基统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
