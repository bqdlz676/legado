# core / host/shelfspan 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfspanHost` class，`core/host/shelfspan/ShelfspanHost.kt:23`，文件 248 行 —— 书架层板跨距状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，跨距钳制、 挠度折算与中撑判定收口在本类，接线侧只能发事件不能就
- `SpanSpec` data class，`core/host/shelfspan/ShelfspanModel.kt:14`，文件 73 行 —— 跨距规格（不可变，外部只读）。 @property spanMm 层板跨距（mm），钳到 [200, 1200]（判据①）。 @proper
- `SpanState` data class，`core/host/shelfspan/ShelfspanModel.kt:26`，文件 73 行 —— 跨距状态快照（不可变，外部只读）。 @property spec 当前跨距规格；未设跨距时跨距恒 0、载重 0（判据⑥ Empty 口径）。
- `ShelfspanEvent` sealed interface，`core/host/shelfspan/ShelfspanModel.kt:33`，文件 73 行 —— 事件封闭集合：书架层板发动作，跨距规则收口在 [ShelfspanHost]。 *
- `ShelfspanMark` enum class，`core/host/shelfspan/ShelfspanModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需中撑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfspanStage` enum class，`core/host/shelfspan/ShelfspanModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needProp） Empty（未设跨距） Failed。 *
- `ShelfspanStats` data class，`core/host/shelfspan/ShelfspanStats.kt:12`，文件 36 行 —— 书架层板跨距统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
