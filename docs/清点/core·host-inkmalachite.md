# core / host/inkmalachite 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkmalachiteHost` class，`core/host/inkmalachite/InkmalachiteHost.kt:17`，文件 249 行 —— 石绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，孔雀石量与胶质比 钳制、石绿层次折算与返黄判定收口在本类，接线侧只能发
- `MalachiteSpec` data class，`core/host/inkmalachite/InkmalachiteModel.kt:14`，文件 73 行 ⚠同名2处 —— 石绿规格（不可变，外部只读）。 @property malachiteG 孔雀石量（g），钳到 [0, 90]，越界计 clamped（判据
- `MalachiteState` data class，`core/host/inkmalachite/InkmalachiteModel.kt:26`，文件 73 行 ⚠同名2处 —— 石绿状态快照（不可变，外部只读）。 @property spec 当前石绿规格。 @property greenness 石绿层次 = mi
- `InkmalachiteEvent` sealed interface，`core/host/inkmalachite/InkmalachiteModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，石量  胶质比钳制与返黄判定规则收口在 [InkmalachiteHost]。 *
- `InkmalachiteMark` enum class，`core/host/inkmalachite/InkmalachiteModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  层级钳制  石绿返黄  空态或 Failed 拒入  非有限输入  重复幂等。 *
- `InkmalachiteStage` enum class，`core/host/inkmalachite/InkmalachiteModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  yellowed） Empty（未设石量） Failed。 *
- `InkmalachiteStats` data class，`core/host/inkmalachite/InkmalachiteStats.kt:12`，文件 36 行 —— 石绿墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
