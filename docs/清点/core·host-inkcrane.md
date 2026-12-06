# core / host/inkcrane 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcraneHost` class，`core/host/inkcrane/InkcraneHost.kt:24`，文件 259 行 —— 墨鹤状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，颈角  墨浓钳制、 优雅度折算与走形判定收口在本类，接线侧只能发事件不能
- `CraneSpec` data class，`core/host/inkcrane/InkcraneModel.kt:14`，文件 73 行 —— 墨鹤规格（不可变，外部只读）。 @property neckAngleDeg 鹤颈弯曲角（度），钳到 [0, 90]（判据①）。 @prop
- `CraneState` data class，`core/host/inkcrane/InkcraneModel.kt:26`，文件 73 行 —— 墨鹤状态快照（不可变，外部只读）。 @property spec 当前墨鹤规格；未设颈角时颈角恒 0、墨浓 0（判据⑥ Empty 口径）。
- `InkcraneEvent` sealed interface，`core/host/inkcrane/InkcraneModel.kt:33`，文件 73 行 —— 事件封闭集合：墨鹤发动作，颈角  墨浓规则收口在 [InkcraneHost]。 *
- `InkcraneMark` enum class，`core/host/inkcrane/InkcraneModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  体态走形  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkcraneStage` enum class，`core/host/inkcrane/InkcraneModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  distorted） Empty（未设颈角） Failed。 *
- `InkcraneStats` data class，`core/host/inkcrane/InkcraneStats.kt:12`，文件 36 行 —— 墨鹤统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
