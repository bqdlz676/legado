# core / host/inkazurite 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 5 个。

- `InkazuriteHost` class，`core/host/inkazurite/InkazuriteHost.kt:17`，文件 254 行 ⚠同名2处 —— 石青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粉重  漂洗次数钳制、 青碧纯度折算与返碱判定收口在本类，接线侧只能发
- `AzuriteSpec` data class，`core/host/inkazurite/InkazuriteModel.kt:14`，文件 73 行 ⚠同名2处 —— 石青墨规格（不可变，外部只读）。 @property azuritePowderG 石青粉重（克），钳到 [0, 80]（判据①）。 @pr
- `AzuriteState` data class，`core/host/inkazurite/InkazuriteModel.kt:26`，文件 73 行 ⚠同名2处 —— 石青墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设粉重时粉重恒 0、漂洗次数恒 0（判据⑥ Empty 口径
- `InkazuriteEvent` sealed interface，`core/host/inkazurite/InkazuriteModel.kt:33`，文件 73 行 ⚠同名2处 —— 事件封闭集合：石青墨发动作，粉重  漂洗次数规则收口在 [InkazuriteHost]。 *
- `InkazuriteMark` enum class，`core/host/inkazurite/InkazuriteModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  返碱  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkazuriteStage` enum class，`core/host/inkazurite/InkazuriteModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  efflorescent） Empty（未设粉重） Failed。 *
- `InkazuriteStats` data class，`core/host/inkazurite/InkazuriteStats.kt:12`，文件 36 行 ⚠同名2处 —— 石青墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
