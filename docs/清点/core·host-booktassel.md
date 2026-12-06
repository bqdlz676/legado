# core / host/booktassel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BooktasselHost` class，`core/host/booktassel/BooktasselHost.kt:23`，文件 202 行 —— 书签穗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，穗长钳制、股数派生与 相位回绕收口在本类，接线侧只能发事件不能就地改状
- `TasselSpec` data class，`core/host/booktassel/BooktasselModel.kt:14`，文件 73 行 —— 书签穗规格（不可变，外部只读）。 @property strandCount 穗股数，由 ceil(lengthCm) 派生并钳到 [2, 
- `TasselState` data class，`core/host/booktassel/BooktasselModel.kt:26`，文件 73 行 —— 书签穗状态快照（不可变，外部只读）。 @property spec 当前钳制与派生之后的规格。 @property phase 摆动相位，回
- `BooktasselEvent` sealed interface，`core/host/booktassel/BooktasselModel.kt:33`，文件 73 行 —— 事件封闭集合：书签侧发动作，钳制  派生  相位规则收口在 [BooktasselHost]。 *
- `BooktasselMark` enum class，`core/host/booktassel/BooktasselModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  纠缠  幂等重复  空态拒入  非有限输入进 Failed。 *
- `BooktasselStage` enum class，`core/host/booktassel/BooktasselModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tangled） Empty（未设穗长） Failed。 *
- `BooktasselStats` data class，`core/host/booktassel/BooktasselStats.kt:12`，文件 36 行 —— 书签穗统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
