# core / host/shelfspine 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfspineHost` class，`core/host/shelfspine/ShelfspineHost.kt:23`，文件 239 行 —— 书架书脊面状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间距钳制、 识别率折算与难寻判定收口在本类，接线侧只能发事件不能就
- `SpineSpec` data class，`core/host/shelfspine/ShelfspineModel.kt:14`，文件 73 行 —— 书脊规格（不可变，外部只读）。 @property spineGapMm 相邻书脊间距（mm），钳到 [0, 40]（判据①）。 @prop
- `SpineState` data class，`core/host/shelfspine/ShelfspineModel.kt:26`，文件 73 行 —— 书脊状态快照（不可变，外部只读）。 @property spec 当前书脊规格；未设间距时间距恒 0、倾角 0（判据⑥ Empty 口径）。
- `ShelfspineEvent` sealed interface，`core/host/shelfspine/ShelfspineModel.kt:33`，文件 73 行 —— 事件封闭集合：书架侧发动作，书脊规则收口在 [ShelfspineHost]。 *
- `ShelfspineMark` enum class，`core/host/shelfspine/ShelfspineModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  难寻  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfspineStage` enum class，`core/host/shelfspine/ShelfspineModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  hardToFind） Empty（未设间距） Failed。 *
- `ShelfspineStats` data class，`core/host/shelfspine/ShelfspineStats.kt:12`，文件 36 行 —— 书架书脊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
