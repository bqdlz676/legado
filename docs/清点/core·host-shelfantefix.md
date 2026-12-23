# core / host/shelfantefix 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfantefixHost` class，`core/host/shelfantefix/ShelfantefixHost.kt:17`，文件 251 行 —— 书架瓦檐尖饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，尖饰数  仰角钳制、 天际韵律折算与断脊判定收口在本类，接线侧只
- `AntefixSpec` data class，`core/host/shelfantefix/ShelfantefixModel.kt:14`，文件 73 行 —— 瓦檐尖饰规格（不可变，外部只读）。 @property finialCount 尖饰数，钳到 [1, 24]（判据①）。 @property
- `AntefixState` data class，`core/host/shelfantefix/ShelfantefixModel.kt:26`，文件 73 行 —— 瓦檐尖饰状态快照（不可变，外部只读）。 @property spec 当前规格；未设尖饰时尖饰数恒 1、仰角恒 0（判据⑥ Empty 口径
- `ShelfantefixEvent` sealed interface，`core/host/shelfantefix/ShelfantefixModel.kt:33`，文件 73 行 —— 事件封闭集合：瓦檐尖饰发动作，尖饰数  仰角规则收口在 [ShelfantefixHost]。 *
- `ShelfantefixMark` enum class，`core/host/shelfantefix/ShelfantefixModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断脊  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfantefixStage` enum class，`core/host/shelfantefix/ShelfantefixModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  ridgeBroken） Empty（未设尖饰） Failed。 *
- `ShelfantefixStats` data class，`core/host/shelfantefix/ShelfantefixStats.kt:12`，文件 36 行 —— 书架瓦檐尖饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
