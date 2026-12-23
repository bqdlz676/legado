# core / host/shelfrelic 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfrelicHost` class，`core/host/shelfrelic/ShelfrelicHost.kt:22`，文件 217 行 —— 书架遗珍状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册数  总数钳制与 上锁判定收口在本类，接线侧只能发事件不能就地改状
- `RelicSpec` data class，`core/host/shelfrelic/ShelfrelicModel.kt:14`，文件 70 行 —— 遗珍规格（不可变，外部只读）。 @property relicCount 珍本册数，钳到 [0, totalCount]，超出总数钳回（判据
- `RelicState` data class，`core/host/shelfrelic/ShelfrelicModel.kt:26`，文件 70 行 —— 遗珍状态快照（不可变，外部只读）。 @property spec 当前遗珍规格。 @property rarity 珍稀度 = relicC
- `ShelfrelicEvent` sealed interface，`core/host/shelfrelic/ShelfrelicModel.kt:33`，文件 70 行 —— 事件封闭集合：书架侧发动作，册数  总数钳制与上锁判定规则收口在 [ShelfrelicHost]。 *
- `ShelfrelicMark` enum class，`core/host/shelfrelic/ShelfrelicModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  珍稀上锁  空态或 Failed 拒入  重复幂等。 *
- `ShelfrelicStage` enum class，`core/host/shelfrelic/ShelfrelicModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  locked） Empty（未设总数） Failed。 *
- `ShelfrelicStats` data class，`core/host/shelfrelic/ShelfrelicStats.kt:11`，文件 35 行 —— 遗珍统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
