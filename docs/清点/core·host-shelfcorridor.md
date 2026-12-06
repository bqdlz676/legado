# core / host/shelfcorridor 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcorridorHost` class，`core/host/shelfcorridor/ShelfcorridorHost.kt:23`，文件 232 行 —— 书架过道状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，便利度与逼仄 规则收口在本类，接线侧只能发事件不能就地改状态；适用条
- `CorridorSpec` data class，`core/host/shelfcorridor/ShelfcorridorModel.kt:15`，文件 74 行 —— 过道规格（不可变，外部只读）。 @property aisleWidthMm 过道宽（毫米），钳到 [500, 2000]（判据①）。 @p
- `CorridorState` data class，`core/host/shelfcorridor/ShelfcorridorModel.kt:27`，文件 74 行 —— 过道状态快照（不可变，外部只读）。 @property spec 当前过道规格；未设过道宽时宽取下限、高取下限（判据⑥ Empty）。 @p
- `ShelfcorridorEvent` sealed interface，`core/host/shelfcorridor/ShelfcorridorModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，过道规则收口在 [ShelfcorridorHost]。 *
- `CorridorMark` enum class，`core/host/shelfcorridor/ShelfcorridorModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  逼仄  同参幂等  拒入  非有限输入进 Failed。 *
- `CorridorStage` enum class，`core/host/shelfcorridor/ShelfcorridorModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  cramped） Empty（未设过道宽） Failed。 *
- `ShelfcorridorStats` data class，`core/host/shelfcorridor/ShelfcorridorStats.kt:12`，文件 36 行 —— 书架过道统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
