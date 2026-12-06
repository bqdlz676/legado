# core / host/inkcedar 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcedarHost` class，`core/host/inkcedar/InkcedarHost.kt:23`，文件 254 行 —— 墨柏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，扭势  墨积钳制、 苍古折算与僵硬判定收口在本类，接线侧只能发事件不能就
- `CedarSpec` data class，`core/host/inkcedar/InkcedarModel.kt:14`，文件 73 行 —— 墨柏规格（不可变，外部只读）。 @property trunkTwist 柏干扭势，钳到 [1, 10]（判据①）。 @property i
- `CedarState` data class，`core/host/inkcedar/InkcedarModel.kt:26`，文件 73 行 —— 墨柏状态快照（不可变，外部只读）。 @property spec 当前墨柏规格；未设扭势时扭势恒 0、墨积恒 0（判据⑥ Empty 口径）
- `InkcedarEvent` sealed interface，`core/host/inkcedar/InkcedarModel.kt:33`，文件 73 行 —— 事件封闭集合：墨柏发动作，扭势  墨积规则收口在 [InkcedarHost]。 *
- `InkcedarMark` enum class，`core/host/inkcedar/InkcedarModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  僵硬  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkcedarStage` enum class，`core/host/inkcedar/InkcedarModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  rigid） Empty（未设扭势） Failed。 *
- `InkcedarStats` data class，`core/host/inkcedar/InkcedarStats.kt:12`，文件 36 行 —— 墨柏统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
