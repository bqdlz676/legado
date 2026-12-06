# core / host/shelfechinus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfechinusHost` class，`core/host/shelfechinus/ShelfechinusHost.kt:23`，文件 263 行 —— 卵形垫托状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，瓣数  鼓凸比钳制、 承压过渡折算与开裂判定收口在本类，接线侧只能发
- `EchinusSpec` data class，`core/host/shelfechinus/ShelfechinusModel.kt:14`，文件 73 行 —— 卵形垫托规格（不可变，外部只读）。 @property petalCount 瓣数，钳到 [4, 48]（判据①）。 @property b
- `EchinusState` data class，`core/host/shelfechinus/ShelfechinusModel.kt:26`，文件 73 行 —— 卵形垫托状态快照（不可变，外部只读）。 @property spec 当前规格；未设瓣数时瓣数恒 4、鼓凸比恒 0.05（判据⑥ Empty
- `ShelfechinusEvent` sealed interface，`core/host/shelfechinus/ShelfechinusModel.kt:33`，文件 73 行 —— 事件封闭集合：垫托侧发动作，瓣数  鼓凸比规则收口在 [ShelfechinusHost]。 *
- `ShelfechinusMark` enum class，`core/host/shelfechinus/ShelfechinusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  开裂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfechinusStage` enum class，`core/host/shelfechinus/ShelfechinusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cracked） Empty（未设瓣数） Failed。 *
- `ShelfechinusStats` data class，`core/host/shelfechinus/ShelfechinusStats.kt:12`，文件 36 行 —— 卵形垫托统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
