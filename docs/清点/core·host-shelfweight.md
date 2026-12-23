# core / host/shelfweight 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfweightHost` class，`core/host/shelfweight/ShelfweightHost.kt:23`，文件 261 行 —— 书架压书石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，石重  堆高钳制、 压稳折算与过载判定收口在本类，接线侧只能发事件
- `WeightSpec` data class，`core/host/shelfweight/ShelfweightModel.kt:14`，文件 73 行 —— 压书石规格（不可变，外部只读）。 @property stoneMassKg 压书石重（kg），钳到 [0.5, 5]（判据①）。 @pro
- `WeightState` data class，`core/host/shelfweight/ShelfweightModel.kt:26`，文件 73 行 —— 压书石状态快照（不可变，外部只读）。 @property spec 当前压书石规格；未设石重时石重恒 0、堆高恒 0（判据⑥ Empty 口
- `ShelfweightEvent` sealed interface，`core/host/shelfweight/ShelfweightModel.kt:33`，文件 73 行 —— 事件封闭集合：压书石发动作，石重  堆高规则收口在 [ShelfweightHost]。 *
- `ShelfweightMark` enum class，`core/host/shelfweight/ShelfweightModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  过载  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfweightStage` enum class，`core/host/shelfweight/ShelfweightModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overloaded） Empty（未设石重） Failed。 *
- `ShelfweightStats` data class，`core/host/shelfweight/ShelfweightStats.kt:12`，文件 36 行 —— 书架压书石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
