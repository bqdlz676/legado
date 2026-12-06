# core / host/shelfscotia 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfscotiaHost` class，`core/host/shelfscotia/ShelfscotiaHost.kt:23`，文件 271 行 —— 凹圆线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，槽深  半径钳制、 阴影凹陷折算与积水判定收口在本类，接线侧只能发事
- `ScotiaSpec` data class，`core/host/shelfscotia/ShelfscotiaModel.kt:14`，文件 73 行 —— 线脚规格（不可变，外部只读）。 @property grooveDepthMm 槽深（毫米），钳到 [2, 40]（判据①）。 @prope
- `ScotiaState` data class，`core/host/shelfscotia/ShelfscotiaModel.kt:26`，文件 73 行 —— 线脚状态快照（不可变，外部只读）。 @property spec 当前线脚规格；未设槽深时槽深恒 2、半径恒 90（判据⑥ Empty 口径
- `ShelfscotiaEvent` sealed interface，`core/host/shelfscotia/ShelfscotiaModel.kt:33`，文件 73 行 —— 事件封闭集合：凹圆线脚发动作，槽深  半径规则收口在 [ShelfscotiaHost]。 *
- `ShelfscotiaMark` enum class，`core/host/shelfscotia/ShelfscotiaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  积水  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfscotiaStage` enum class，`core/host/shelfscotia/ShelfscotiaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  pooled） Empty（未设槽深） Failed。 *
- `ShelfscotiaStats` data class，`core/host/shelfscotia/ShelfscotiaStats.kt:12`，文件 36 行 —— 凹圆线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
