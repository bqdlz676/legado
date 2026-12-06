# core / host/shelfmantel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfmantelHost` class，`core/host/shelfmantel/ShelfmantelHost.kt:22`，文件 223 行 —— 书架壁炉架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架长  器物数钳制 与压弯判定收口在本类，接线侧只能发事件不能就地
- `MantelSpec` data class，`core/host/shelfmantel/ShelfmantelModel.kt:15`，文件 71 行 —— 壁炉架规格（不可变，外部只读）。 @property mantelWidthMm 架长（毫米），钳到 [300, 1800]，越界计 cla
- `MantelState` data class，`core/host/shelfmantel/ShelfmantelModel.kt:27`，文件 71 行 —— 壁炉架状态快照（不可变，外部只读）。 @property spec 当前壁炉架规格。 @property loadRatio 承载比 = m
- `ShelfmantelEvent` sealed interface，`core/host/shelfmantel/ShelfmantelModel.kt:34`，文件 71 行 —— 事件封闭集合：排版侧发动作，架长  器物数钳制与压弯判定规则收口在 [ShelfmantelHost]。 *
- `ShelfmantelMark` enum class，`core/host/shelfmantel/ShelfmantelModel.kt:47`，文件 71 行 —— 本包内收口标记：常规接受  层级钳制  壁炉架压弯  空态或 Failed 拒入  重复幂等。 *
- `ShelfmantelStage` enum class，`core/host/shelfmantel/ShelfmantelModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  sags） Empty（未设架长） Failed。 *
- `ShelfmantelStats` data class，`core/host/shelfmantel/ShelfmantelStats.kt:11`，文件 35 行 —— 壁炉架统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
