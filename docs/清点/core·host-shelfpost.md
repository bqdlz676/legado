# core / host/shelfpost 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfpostHost` class，`core/host/shelfpost/ShelfpostHost.kt:22`，文件 226 行 —— 书架侧柱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱径  进深钳制与 斜撑判定收口在本类，接线侧只能发事件不能就地改状
- `PostSpec` data class，`core/host/shelfpost/ShelfpostModel.kt:14`，文件 70 行 —— 侧柱规格（不可变，外部只读）。 @property postDiameterMm 柱径（mm），钳到 [20, 120]，越界计 clamp
- `PostState` data class，`core/host/shelfpost/ShelfpostModel.kt:26`，文件 70 行 —— 侧柱状态快照（不可变，外部只读）。 @property spec 当前侧柱规格。 @property stability 侧向稳定度 = m
- `ShelfpostEvent` sealed interface，`core/host/shelfpost/ShelfpostModel.kt:33`，文件 70 行 —— 事件封闭集合：排版侧发动作，柱径  进深钳制与斜撑判定规则收口在 [ShelfpostHost]。 *
- `ShelfpostMark` enum class，`core/host/shelfpost/ShelfpostModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  稳定不足需斜撑  空态或 Failed 拒入  重复幂等。 *
- `ShelfpostStage` enum class，`core/host/shelfpost/ShelfpostModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  needsBrace） Empty（未设柱径） Failed。 *
- `ShelfpostStats` data class，`core/host/shelfpost/ShelfpostStats.kt:11`，文件 35 行 —— 书架侧柱统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
