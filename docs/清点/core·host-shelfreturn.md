# core / host/shelfreturn 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfreturnHost` class，`core/host/shelfreturn/ShelfreturnHost.kt:23`，文件 258 行 —— 回纹边饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，回环数  线宽钳制、 往复节律折算与断线判定收口在本类，接线侧只能发
- `ReturnSpec` data class，`core/host/shelfreturn/ShelfreturnModel.kt:14`，文件 73 行 —— 回纹边饰规格（不可变，外部只读）。 @property loopCount 回环数，钳到 [2, 60]（判据①）。 @property l
- `ReturnState` data class，`core/host/shelfreturn/ShelfreturnModel.kt:26`，文件 73 行 —— 回纹边饰状态快照（不可变，外部只读）。 @property spec 当前回纹规格；未设回环时回环数恒 2、线宽恒 0.5mm（判据⑥ Em
- `ShelfreturnEvent` sealed interface，`core/host/shelfreturn/ShelfreturnModel.kt:33`，文件 73 行 —— 事件封闭集合：边饰侧发动作，回环数  线宽规则收口在 [ShelfreturnHost]。 *
- `ShelfreturnMark` enum class，`core/host/shelfreturn/ShelfreturnModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断线  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfreturnStage` enum class，`core/host/shelfreturn/ShelfreturnModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  broken） Empty（未设回环） Failed。 *
- `ShelfreturnStats` data class，`core/host/shelfreturn/ShelfreturnStats.kt:12`，文件 36 行 —— 回纹边饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
