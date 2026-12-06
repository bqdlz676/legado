# core / host/shelfcymatium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfcymatiumHost` class，`core/host/shelfcymatium/ShelfcymatiumHost.kt:17`，文件 251 行 —— 反曲线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧背  挑檐钳制、 浪形过渡折算与折损判定收口在本类，接线侧只能发事
- `CymatiumSpec` data class，`core/host/shelfcymatium/ShelfcymatiumModel.kt:14`，文件 73 行 ⚠同名2处 —— 反曲线脚规格（不可变，外部只读）。 @property ogeeHeightMm 弧背高（毫米），钳到 [4, 60]（判据①）。 @pro
- `CymatiumState` data class，`core/host/shelfcymatium/ShelfcymatiumModel.kt:26`，文件 73 行 ⚠同名2处 —— 反曲线脚状态快照（不可变，外部只读）。 @property spec 当前规格；未设弧背时弧背高恒取下限、挑檐恒取下限（判据⑥ Empty 
- `ShelfcymatiumEvent` sealed interface，`core/host/shelfcymatium/ShelfcymatiumModel.kt:33`，文件 73 行 —— 事件封闭集合：反曲线脚发动作，弧背  挑檐规则收口在 [ShelfcymatiumHost]。 *
- `ShelfcymatiumMark` enum class，`core/host/shelfcymatium/ShelfcymatiumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  折损  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcymatiumStage` enum class，`core/host/shelfcymatium/ShelfcymatiumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  fractured） Empty（未设弧背） Failed。 *
- `ShelfcymatiumStats` data class，`core/host/shelfcymatium/ShelfcymatiumStats.kt:12`，文件 36 行 —— 反曲线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
