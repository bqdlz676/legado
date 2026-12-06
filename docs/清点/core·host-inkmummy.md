# core / host/inkmummy 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkmummyHost` class，`core/host/inkmummy/InkmummyHost.kt:23`，文件 255 行 —— 木乃伊棕墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例  遍数钳制、 遮盖力折算与结块判定收口在本类，接线侧只能发事
- `MummySpec` data class，`core/host/inkmummy/InkmummyModel.kt:14`，文件 73 行 —— 棕墨规格（不可变，外部只读）。 @property resinRatio 树脂比例，钳到 [0, 1]（判据①）。 @property gr
- `MummyState` data class，`core/host/inkmummy/InkmummyModel.kt:26`，文件 73 行 —— 棕墨状态快照（不可变，外部只读）。 @property spec 当前棕墨规格；未设树脂时比例恒 0、遍数恒 0（判据⑥ Empty 口径）
- `InkmummyEvent` sealed interface，`core/host/inkmummy/InkmummyModel.kt:33`，文件 73 行 —— 事件封闭集合：墨侧发动作，比例  遍数规则收口在 [InkmummyHost]。 *
- `InkmummyMark` enum class，`core/host/inkmummy/InkmummyModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  结块  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkmummyStage` enum class，`core/host/inkmummy/InkmummyModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  clumped） Empty（未设树脂） Failed。 *
- `InkmummyStats` data class，`core/host/inkmummy/InkmummyStats.kt:12`，文件 36 行 —— 木乃伊棕墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
