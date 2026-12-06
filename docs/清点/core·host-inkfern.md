# core / host/inkfern 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkfernHost` class，`core/host/inkfern/InkfernHost.kt:22`，文件 226 行 —— 墨蕨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，羽片数  墨绿浓淡钳制 与团蹙判定收口在本类，接线侧只能发事件不能就地改
- `FernSpec` data class，`core/host/inkfern/InkfernModel.kt:15`，文件 71 行 —— 墨蕨规格（不可变，外部只读）。 @property frondCount 羽叶片数，钳到 [3, 15]，越界计 clamped（判据①）。
- `FernState` data class，`core/host/inkfern/InkfernModel.kt:27`，文件 71 行 —— 墨蕨状态快照（不可变，外部只读）。 @property spec 当前墨蕨规格。 @property spread 舒展度 = min(1,
- `InkfernEvent` sealed interface，`core/host/inkfern/InkfernModel.kt:34`，文件 71 行 —— 事件封闭集合：排版侧发动作，羽片数  墨绿钳制与团蹙判定规则收口在 [InkfernHost]。 *
- `InkfernMark` enum class，`core/host/inkfern/InkfernModel.kt:47`，文件 71 行 —— 本包内收口标记：常规接受  层级钳制  团蹙  空态或 Failed 拒入  重复幂等。 *
- `InkfernStage` enum class，`core/host/inkfern/InkfernModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  curled） Empty（未设羽片） Failed。 *
- `InkfernStats` data class，`core/host/inkfern/InkfernStats.kt:11`，文件 35 行 —— 墨蕨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
