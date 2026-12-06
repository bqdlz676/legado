# core / host/inkindianyellow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkindianyellowHost` class，`core/host/inkindianyellow/InkindianyellowHost.kt:23`，文件 255 行 —— 印度黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浓缩度  时长钳制、 澄澈度折算与结皮判定收口在本类，接线侧只能发事
- `IndianyellowSpec` data class，`core/host/inkindianyellow/InkindianyellowModel.kt:14`，文件 73 行 —— 印度黄墨规格（不可变，外部只读）。 @property concentrateRatio 浓缩度，钳到 [0, 1]（判据①）。 @prop
- `IndianyellowState` data class，`core/host/inkindianyellow/InkindianyellowModel.kt:26`，文件 73 行 —— 印度黄墨状态快照（不可变，外部只读）。 @property spec 当前黄墨规格；未设浓缩度时浓缩度恒 0、时长恒 0（判据⑥ Empty
- `InkindianyellowEvent` sealed interface，`core/host/inkindianyellow/InkindianyellowModel.kt:33`，文件 73 行 —— 事件封闭集合：墨色侧发动作，浓缩度  时长规则收口在 [InkindianyellowHost]。 *
- `InkindianyellowMark` enum class，`core/host/inkindianyellow/InkindianyellowModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  结皮  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkindianyellowStage` enum class，`core/host/inkindianyellow/InkindianyellowModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  skinned） Empty（未设浓缩） Failed。 *
- `InkindianyellowStats` data class，`core/host/inkindianyellow/InkindianyellowStats.kt:12`，文件 36 行 —— 印度黄墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
