# core / host/shelfkerf 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfkerfHost` class，`core/host/shelfkerf/ShelfkerfHost.kt:24`，文件 237 行 —— 书架锯缝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锯缝宽  书厚差钳制与 夹书判定收口在本类，接线侧只能发事件不能就地
- `KerfSpec` data class，`core/host/shelfkerf/ShelfkerfModel.kt:14`，文件 70 行 —— 锯缝规格（不可变，外部只读）。 @property gapWidthMm 锯缝宽（mm），钳到 [0, 20]，越界计 clamped（判据
- `KerfState` data class，`core/host/shelfkerf/ShelfkerfModel.kt:26`，文件 70 行 —— 锯缝状态快照（不可变，外部只读）。 @property spec 当前锯缝规格。 @property fit 贴合度 = min(1, 1 
- `ShelfkerfEvent` sealed interface，`core/host/shelfkerf/ShelfkerfModel.kt:33`，文件 70 行 —— 事件封闭集合：书架侧发动作，锯缝宽  书厚差钳制与夹书判定规则收口在 [ShelfkerfHost]。 *
- `ShelfkerfMark` enum class，`core/host/shelfkerf/ShelfkerfModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  夹书  空态或 Failed 拒入  重复幂等。 *
- `ShelfkerfStage` enum class，`core/host/shelfkerf/ShelfkerfModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  pinching） Empty（未设锯缝） Failed。 *
- `ShelfkerfStats` data class，`core/host/shelfkerf/ShelfkerfStats.kt:11`，文件 35 行 —— 书架锯缝统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
