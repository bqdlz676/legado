# core / host/shelfcorbel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcorbelHost` class，`core/host/shelfcorbel/ShelfcorbelHost.kt:22`，文件 260 行 —— 挑檐石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，出挑  承重钳制、 托举力折算与开裂判定收口在本类，接线侧只能发事件不
- `CorbelSpec` data class，`core/host/shelfcorbel/ShelfcorbelModel.kt:14`，文件 73 行 —— 挑檐石规格（不可变，外部只读）。 @property projectionMm 出挑深度（毫米），钳到 [20, 600]（判据①）。 @p
- `CorbelState` data class，`core/host/shelfcorbel/ShelfcorbelModel.kt:26`，文件 73 行 —— 挑檐石状态快照（不可变，外部只读）。 @property spec 当前挑檐石规格；未设出挑时出挑深度恒 20、承重恒 0（判据⑥ Empt
- `ShelfcorbelEvent` sealed interface，`core/host/shelfcorbel/ShelfcorbelModel.kt:33`，文件 73 行 —— 事件封闭集合：挑檐石发动作，出挑  承重规则收口在 [ShelfcorbelHost]。 *
- `ShelfcorbelMark` enum class，`core/host/shelfcorbel/ShelfcorbelModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  开裂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcorbelStage` enum class，`core/host/shelfcorbel/ShelfcorbelModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cracked） Empty（未设出挑） Failed。 *
- `ShelfcorbelStats` data class，`core/host/shelfcorbel/ShelfcorbelStats.kt:13`，文件 39 行 —— 挑檐石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
