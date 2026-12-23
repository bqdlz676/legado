# core / host/inkfog 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkfogHost` class，`core/host/inkfog/InkfogHost.kt:22`，文件 223 行 —— 墨雾状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雾层  墨淡钳制与 浑浊判定收口在本类，接线侧只能发事件不能就地改状态；
- `FogSpec` data class，`core/host/inkfog/InkfogModel.kt:14`，文件 70 行 —— 墨雾规格（不可变，外部只读）。 @property fogLayers 雾层数，钳到 [1, 8]，越界计 clamped（判据①）。 @p
- `FogState` data class，`core/host/inkfog/InkfogModel.kt:26`，文件 70 行 —— 墨雾状态快照（不可变，外部只读）。 @property spec 当前墨雾规格。 @property haze 朦胧度 = min(1, 雾
- `InkfogEvent` sealed interface，`core/host/inkfog/InkfogModel.kt:33`，文件 70 行 —— 事件封闭集合：排版侧发动作，雾层  墨淡钳制与浑浊判定规则收口在 [InkfogHost]。 *
- `InkfogMark` enum class，`core/host/inkfog/InkfogModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  雾浓浑浊  空态或 Failed 拒入  重复幂等。 *
- `InkfogStage` enum class，`core/host/inkfog/InkfogModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  murky） Empty（未设雾层） Failed。 *
- `InkfogStats` data class，`core/host/inkfog/InkfogStats.kt:11`，文件 35 行 —— 墨雾统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
