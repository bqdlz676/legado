# core / host/inkruddle 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkruddleHost` class，`core/host/inkruddle/InkruddleHost.kt:23`，文件 253 行 —— 赭石墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粉量  黏度钳制、 沉稳度折算与沉渣判定收口在本类，接线侧只能发事件不
- `RuddleSpec` data class，`core/host/inkruddle/InkruddleModel.kt:14`，文件 73 行 —— 赭石墨规格（不可变，外部只读）。 @property ochrePowderG 赭石粉量（克），钳到 [0, 80]（判据①）。 @prop
- `RuddleState` data class，`core/host/inkruddle/InkruddleModel.kt:26`，文件 73 行 —— 赭石墨状态快照（不可变，外部只读）。 @property spec 当前墨料规格；未设赭粉时粉量恒 0、黏度恒 0（判据⑥ Empty 口径
- `InkruddleEvent` sealed interface，`core/host/inkruddle/InkruddleModel.kt:33`，文件 73 行 —— 事件封闭集合：赭石墨发动作，粉量  黏度规则收口在 [InkruddleHost]。 *
- `InkruddleMark` enum class，`core/host/inkruddle/InkruddleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  沉渣  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkruddleStage` enum class，`core/host/inkruddle/InkruddleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sediment） Empty（未设赭粉） Failed。 *
- `InkruddleStats` data class，`core/host/inkruddle/InkruddleStats.kt:12`，文件 36 行 —— 赭石墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
