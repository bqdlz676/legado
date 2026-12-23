# core / host/inkpuddle 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkpuddleHost` class，`core/host/inkpuddle/InkpuddleHost.kt:22`，文件 213 行 —— 墨洼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，洼深  倾角钳制与反光 判定收口在本类，接线侧只能发事件不能就地改状态；
- `PuddleSpec` data class，`core/host/inkpuddle/InkpuddleModel.kt:14`，文件 73 行 —— 单洼规格（不可变，外部只读）。 @property depthMm 洼深（mm），钳到 [0, 0.8]，越界计 clamped（判据①）。
- `PuddleState` data class，`core/host/inkpuddle/InkpuddleModel.kt:26`，文件 73 行 —— 墨洼状态快照（不可变，外部只读）。 @property spec 当前墨洼规格。 @property poolRadius 墨面半径 = 1
- `InkpuddleEvent` sealed interface，`core/host/inkpuddle/InkpuddleModel.kt:33`，文件 73 行 —— 事件封闭集合：纸面侧发动作，洼深  倾角钳制与反光判定规则收口在 [InkpuddleHost]。 *
- `InkpuddleMark` enum class，`core/host/inkpuddle/InkpuddleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  层级钳制  反光  干洼  空态拒入  重复幂等。 *
- `InkpuddleStage` enum class，`core/host/inkpuddle/InkpuddleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  gleamed  flat） Empty（未设洼深） Failed。 *
- `InkpuddleStats` data class，`core/host/inkpuddle/InkpuddleStats.kt:11`，文件 37 行 —— 墨洼统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
