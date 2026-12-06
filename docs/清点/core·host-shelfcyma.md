# core / host/shelfcyma 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcymaHost` class，`core/host/shelfcyma/ShelfcymaHost.kt:17`，文件 249 行 —— 书架反曲线檐状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，波数钳制、 曲线张力折算与断裂判定收口在本类，接线侧只能发事件不
- `CymaSpec` data class，`core/host/shelfcyma/ShelfcymaModel.kt:14`，文件 73 行 —— 曲线檐规格（不可变，外部只读）。 @property waveCount 波峰数，钳到 [1, 16]（判据①）。 @property am
- `CymaState` data class，`core/host/shelfcyma/ShelfcymaModel.kt:26`，文件 73 行 —— 曲线檐状态快照（不可变，外部只读）。 @property spec 当前曲线檐规格；未设波数时波峰恒 0、波幅 0（判据⑥ Empty 口径
- `ShelfcymaEvent` sealed interface，`core/host/shelfcyma/ShelfcymaModel.kt:33`，文件 73 行 —— 事件封闭集合：书架曲线檐发动作，张力规则收口在 [ShelfcymaHost]。 *
- `ShelfcymaMark` enum class，`core/host/shelfcyma/ShelfcymaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断裂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcymaStage` enum class，`core/host/shelfcyma/ShelfcymaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  fractured） Empty（未设波数） Failed。 *
- `ShelfcymaStats` data class，`core/host/shelfcyma/ShelfcymaStats.kt:12`，文件 36 行 —— 书架反曲线檐统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
