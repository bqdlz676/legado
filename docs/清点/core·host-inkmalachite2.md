# core / host/inkmalachite2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Inkmalachite2Host` class，`core/host/inkmalachite2/Inkmalachite2Host.kt:16`，文件 211 行 —— 石绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，碎料比  胶结比钳制、 石绿层次折算与结饼判定收口在本类，接线侧只能发
- `MalachiteSpec` data class，`core/host/inkmalachite2/Inkmalachite2Model.kt:14`，文件 76 行 ⚠同名2处 —— 石绿规格（不可变，外部只读）。 @property crushRatio 碎料比，钳到 [0, 1]（判据①）。 @property bin
- `MalachiteState` data class，`core/host/inkmalachite2/Inkmalachite2Model.kt:26`，文件 76 行 ⚠同名2处 —— 石绿状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property v
- `MalachiteEvent` sealed interface，`core/host/inkmalachite2/Inkmalachite2Model.kt:33`，文件 76 行 —— 事件封闭集合：石绿发动作，碎料比  胶结比  结饼规则收口在 [Inkmalachite2Host]。 *
- `MalachiteMark` enum class，`core/host/inkmalachite2/Inkmalachite2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  结饼达成  同参幂等  胶薄拒入  非有限输入进 INVALID。 *
- `MalachiteStage` enum class，`core/host/inkmalachite2/Inkmalachite2Model.kt:70`，文件 76 行 —— 宿主四态：Lumpy（初始未调） Crushed（已调参未结饼） Vivid（结饼达成） Reset（已复位）。 *
- `Inkmalachite2Stats` data class，`core/host/inkmalachite2/Inkmalachite2Stats.kt:13`，文件 69 行 —— 石绿墨统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
