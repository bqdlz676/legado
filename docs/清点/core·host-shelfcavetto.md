# core / host/shelfcavetto 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcavettoHost` class，`core/host/shelfcavetto/ShelfcavettoHost.kt:23`，文件 263 行 —— 凹弧线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧半径  出挑深度钳制、 阴影层次折算与啃边判定收口在本类，接线侧只
- `CavettoSpec` data class，`core/host/shelfcavetto/ShelfcavettoModel.kt:14`，文件 73 行 —— 凹弧线脚规格（不可变，外部只读）。 @property radiusMm 弧半径（毫米），钳到 [3, 60]，越界计 clamped（判据
- `CavettoState` data class，`core/host/shelfcavetto/ShelfcavettoModel.kt:26`，文件 73 行 —— 凹弧线脚状态快照（不可变，外部只读）。 @property spec 当前线脚规格；未设弧半径时半径恒下限、出挑恒下限（判据⑥ Empty 
- `ShelfcavettoEvent` sealed interface，`core/host/shelfcavetto/ShelfcavettoModel.kt:33`，文件 73 行 —— 事件封闭集合：书架线脚发动作，弧半径  出挑深度钳制与啃边判定规则收口在 [ShelfcavettoHost]。 *
- `ShelfcavettoMark` enum class，`core/host/shelfcavetto/ShelfcavettoModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  线脚啃边  同参幂等  空态或 Failed 拒入  非有限输入。 *
- `ShelfcavettoStage` enum class，`core/host/shelfcavetto/ShelfcavettoModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  nicked） Empty（未设弧半径） Failed。 *
- `ShelfcavettoStats` data class，`core/host/shelfcavetto/ShelfcavettoStats.kt:12`，文件 36 行 —— 凹弧线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
