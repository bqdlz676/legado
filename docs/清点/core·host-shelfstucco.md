# core / host/shelfstucco 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfstuccoHost` class，`core/host/shelfstucco/ShelfstuccoHost.kt:24`，文件 257 行 —— 灰泥饰面状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，厚度  砂灰比钳制、 附着力折算与起壳判定收口在本类，接线侧只能发事
- `StuccoSpec` data class，`core/host/shelfstucco/ShelfstuccoModel.kt:14`，文件 73 行 —— 灰泥饰面规格（不可变，外部只读）。 @property plasterThicknessMm 灰浆厚度（毫米），钳到 [1, 30]（判据①
- `StuccoState` data class，`core/host/shelfstucco/ShelfstuccoModel.kt:26`，文件 73 行 —— 灰泥饰面状态快照（不可变，外部只读）。 @property spec 当前饰面规格；未设灰厚时厚度恒 1、砂灰比恒 0（判据⑥ Empty 
- `ShelfstuccoEvent` sealed interface，`core/host/shelfstucco/ShelfstuccoModel.kt:33`，文件 73 行 —— 事件封闭集合：灰泥饰面发动作，厚度  砂灰比规则收口在 [ShelfstuccoHost]。 *
- `ShelfstuccoMark` enum class，`core/host/shelfstucco/ShelfstuccoModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  起壳  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfstuccoStage` enum class，`core/host/shelfstucco/ShelfstuccoModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  shelling） Empty（未设灰厚） Failed。 *
- `ShelfstuccoStats` data class，`core/host/shelfstucco/ShelfstuccoStats.kt:12`，文件 36 行 —— 灰泥饰面统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
