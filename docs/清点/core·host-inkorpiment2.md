# core / host/inkorpiment2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Inkorpiment2Host` class，`core/host/inkorpiment2/Inkorpiment2Host.kt:16`，文件 207 行 —— 雌黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，硫比  胶比钳制、 光泽折算与光泽达成判定收口在本类，接线侧只能发事件
- `OrpimentSpec` data class，`core/host/inkorpiment2/Inkorpiment2Model.kt:14`，文件 76 行 ⚠同名2处 —— 雌黄墨规格（不可变，外部只读）。 @property sulfurRatio 硫比归一值，钳到 [0, 1]（判据①）。 @property
- `OrpimentState` data class，`core/host/inkorpiment2/Inkorpiment2Model.kt:26`，文件 76 行 ⚠同名2处 —— 雌黄墨状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `Inkorpiment2Event` sealed interface，`core/host/inkorpiment2/Inkorpiment2Model.kt:33`，文件 76 行 —— 事件封闭集合：雌黄墨发动作，硫比  胶比  研磨规则收口在 [Inkorpiment2Host]。 *
- `OrpimentMark` enum class，`core/host/inkorpiment2/Inkorpiment2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  光泽达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `OrpimentStage` enum class，`core/host/inkorpiment2/Inkorpiment2Model.kt:70`，文件 76 行 —— 宿主四态：Dull（初墨无光） Polished（已调参未达光泽） Lustrous（光泽达成） Reset（已复位）。 *
- `Inkorpiment2Stats` data class，`core/host/inkorpiment2/Inkorpiment2Stats.kt:13`，文件 69 行 —— 雌黄墨统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
