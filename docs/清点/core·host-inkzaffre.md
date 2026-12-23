# core / host/inkzaffre 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkzaffreHost` class，`core/host/inkzaffre/InkzaffreHost.kt:23`，文件 255 行 —— 钴蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度  次数钳制、 沉稳度折算与发灰判定收口在本类，接线侧只能发事件不能
- `ZaffreSpec` data class，`core/host/inkzaffre/InkzaffreModel.kt:14`，文件 73 行 —— 钴矿规格（不可变，外部只读）。 @property cobaltPurity 钴矿纯度，钳到 [0, 1]（判据①）。 @property 
- `ZaffreState` data class，`core/host/inkzaffre/InkzaffreModel.kt:26`，文件 73 行 —— 钴蓝状态快照（不可变，外部只读）。 @property spec 当前钴矿规格；未设纯度时纯度恒 0、煅烧次数恒 0（判据⑥ Empty 口
- `InkzaffreEvent` sealed interface，`core/host/inkzaffre/InkzaffreModel.kt:33`，文件 73 行 —— 事件封闭集合：钴蓝侧发动作，煅烧规则收口在 [InkzaffreHost]。 *
- `InkzaffreMark` enum class，`core/host/inkzaffre/InkzaffreModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发灰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkzaffreStage` enum class，`core/host/inkzaffre/InkzaffreModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  ashen） Empty（未设钴矿） Failed。 *
- `InkzaffreStats` data class，`core/host/inkzaffre/InkzaffreStats.kt:12`，文件 36 行 —— 钴蓝统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
