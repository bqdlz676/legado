# core / host/shelfplatband 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfplatbandHost` class，`core/host/shelfplatband/ShelfplatbandHost.kt:23`，文件 258 行 —— 平板带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带宽  层级钳制、 立面分隔度折算与偏斜判定收口在本类，接线侧只能发事
- `PlatbandSpec` data class，`core/host/shelfplatband/ShelfplatbandModel.kt:14`，文件 73 行 —— 平板带规格（不可变，外部只读）。 @property bandWidthMm 带宽（毫米），钳到 [10, 200]（判据①）。 @prop
- `PlatbandState` data class，`core/host/shelfplatband/ShelfplatbandModel.kt:26`，文件 73 行 —— 平板带状态快照（不可变，外部只读）。 @property spec 当前平板带规格；未设带宽时带宽恒下限、层级恒下限（判据⑥ Empty 口
- `ShelfplatbandEvent` sealed interface，`core/host/shelfplatband/ShelfplatbandModel.kt:33`，文件 73 行 —— 事件封闭集合：平板带发动作，带宽  层级规则收口在 [ShelfplatbandHost]。 *
- `ShelfplatbandMark` enum class，`core/host/shelfplatband/ShelfplatbandModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  偏斜  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfplatbandStage` enum class，`core/host/shelfplatband/ShelfplatbandModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  skewed） Empty（未设带宽） Failed。 *
- `ShelfplatbandStats` data class，`core/host/shelfplatband/ShelfplatbandStats.kt:12`，文件 36 行 —— 平板带统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
