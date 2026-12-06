# core / host/inksinopia 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InksinopiaHost` class，`core/host/inksinopia/InksinopiaHost.kt:17`，文件 249 行 —— 赭红墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，矿量钳制、 砖红匀度折算与夹晶判定收口在本类，接线侧只能发事件不能就地
- `SinopiaSpec` data class，`core/host/inksinopia/InksinopiaModel.kt:14`，文件 73 行 —— 赭墨规格（不可变，外部只读）。 @property hematiteG 赤铁矿量（g），钳到 [0, 80]（判据①）。 @property
- `SinopiaState` data class，`core/host/inksinopia/InksinopiaModel.kt:26`，文件 73 行 —— 赭墨状态快照（不可变，外部只读）。 @property spec 当前赭墨规格；未设矿量时矿量恒 0、圈数 0（判据⑥ Empty 口径）。
- `InksinopiaEvent` sealed interface，`core/host/inksinopia/InksinopiaModel.kt:33`，文件 73 行 —— 事件封闭集合：赭红墨发动作，赭墨规则收口在 [InksinopiaHost]。 *
- `InksinopiaMark` enum class，`core/host/inksinopia/InksinopiaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  夹晶  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InksinopiaStage` enum class，`core/host/inksinopia/InksinopiaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  gritty） Empty（未设矿量） Failed。 *
- `InksinopiaStats` data class，`core/host/inksinopia/InksinopiaStats.kt:12`，文件 36 行 —— 赭红墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
