# core / host/inksmalt2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Inksmalt2Host` class，`core/host/inksmalt2/Inksmalt2Host.kt:16`，文件 203 行 —— 花青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钴  灰配比钳制、 成色纯度折算与夹灰粒判定收口在本类，接线侧只能发事
- `SmaltSpec` data class，`core/host/inksmalt2/Inksmalt2Model.kt:14`，文件 76 行 ⚠同名2处 —— 花青墨规格（不可变，外部只读）。 @property cobaltRatio 钴料配比归一值，钳到 [0, 1]（判据①）。 @proper
- `SmaltState` data class，`core/host/inksmalt2/Inksmalt2Model.kt:26`，文件 76 行 ⚠同名2处 —— 花青墨状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `Inksmalt2Event` sealed interface，`core/host/inksmalt2/Inksmalt2Model.kt:33`，文件 76 行 —— 事件封闭集合：花青墨发动作，钴  灰配比与碾磨规则收口在 [Inksmalt2Host]。 *
- `SmaltMark` enum class，`core/host/inksmalt2/Inksmalt2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  碾磨成墨  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `SmaltStage` enum class，`core/host/inksmalt2/Inksmalt2Model.kt:70`，文件 76 行 —— 宿主四态：Coarse（粗料未调） Milled（已调参未碾磨） Pure（碾磨成墨） Reset（已复位）。 *
- `Inksmalt2Stats` data class，`core/host/inksmalt2/Inksmalt2Stats.kt:13`，文件 69 行 —— 花青墨统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
