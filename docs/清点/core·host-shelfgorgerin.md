# core / host/shelfgorgerin 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfgorgerinHost` class，`core/host/shelfgorgerin/ShelfgorgerinHost.kt:17`，文件 247 行 —— 柱颈带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带高与收颈比 钳制、承托稳度折算与压颈判定收口在本类，接线侧只能发事件
- `GorgerinSpec` data class，`core/host/shelfgorgerin/ShelfgorgerinModel.kt:14`，文件 73 行 —— 柱颈带规格（不可变，外部只读）。 @property bandHeightMm 带高（毫米），钳到 [1, 60]（判据①）。 @prope
- `GorgerinState` data class，`core/host/shelfgorgerin/ShelfgorgerinModel.kt:26`，文件 73 行 —— 柱颈带状态快照（不可变，外部只读）。 @property spec 当前规格；未设带高时带高取下限、收颈比取下限（判据⑥ Empty）。 @
- `ShelfgorgerinEvent` sealed interface，`core/host/shelfgorgerin/ShelfgorgerinModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，柱颈带规则收口在 [ShelfgorgerinHost]。 *
- `ShelfgorgerinMark` enum class，`core/host/shelfgorgerin/ShelfgorgerinModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  压颈  同参幂等  拒入  非法输入进 Failed。 *
- `ShelfgorgerinStage` enum class，`core/host/shelfgorgerin/ShelfgorgerinModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  pinched） Empty（未设带高） Failed。 *
- `ShelfgorgerinStats` data class，`core/host/shelfgorgerin/ShelfgorgerinStats.kt:12`，文件 36 行 —— 柱颈带统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
