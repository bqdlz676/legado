# core / host/inkrouge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkrougeHost` class，`core/host/inkrouge/InkrougeHost.kt:23`，文件 255 行 —— 胭脂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，朱砂  胶浓度钳制、 艳度折算与淤滞判定收口在本类，接线侧只能发事件不
- `RougeSpec` data class，`core/host/inkrouge/InkrougeModel.kt:14`，文件 73 行 —— 胭脂墨规格（不可变，外部只读）。 @property cinnabarRatio 朱砂比例，钳到 [0, 1]（判据①）。 @propert
- `RougeState` data class，`core/host/inkrouge/InkrougeModel.kt:26`，文件 73 行 —— 胭脂墨状态快照（不可变，外部只读）。 @property spec 当前胭脂墨规格；未设朱砂时朱砂比例恒 0、胶浓度恒 0（判据⑥ Empt
- `InkrougeEvent` sealed interface，`core/host/inkrouge/InkrougeModel.kt:33`，文件 73 行 —— 事件封闭集合：胭脂墨发动作，朱砂  胶规则收口在 [InkrougeHost]。 *
- `InkrougeMark` enum class，`core/host/inkrouge/InkrougeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  淤滞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkrougeStage` enum class，`core/host/inkrouge/InkrougeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sluggish） Empty（未设朱砂） Failed。 *
- `InkrougeStats` data class，`core/host/inkrouge/InkrougeStats.kt:12`，文件 36 行 —— 胭脂墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
