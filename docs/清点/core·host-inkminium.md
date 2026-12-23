# core / host/inkminium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkminiumHost` class，`core/host/inkminium/InkminiumHost.kt:17`，文件 252 行 —— 铅丹墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铅丹钳制、 正红显色折算与发暗判定收口在本类，接线侧只能发事件不能就地
- `MiniumSpec` data class，`core/host/inkminium/InkminiumModel.kt:14`，文件 73 行 —— 铅丹墨规格（不可变，外部只读）。 @property leadOxideG 铅丹量（g），钳到 [0, 70]（判据①）。 @propert
- `MiniumState` data class，`core/host/inkminium/InkminiumModel.kt:26`，文件 73 行 —— 铅丹墨状态快照（不可变，外部只读）。 @property spec 当前铅丹墨规格；未设铅丹时铅丹恒 0、调次 0（判据⑥ Empty 口径
- `InkminiumEvent` sealed interface，`core/host/inkminium/InkminiumModel.kt:33`，文件 73 行 —— 事件封闭集合：铅丹墨发动作，墨色规则收口在 [InkminiumHost]。 *
- `InkminiumMark` enum class，`core/host/inkminium/InkminiumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkminiumStage` enum class，`core/host/inkminium/InkminiumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  darkening） Empty（未设铅丹） Failed。 *
- `InkminiumStats` data class，`core/host/inkminium/InkminiumStats.kt:12`，文件 36 行 —— 铅丹墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
