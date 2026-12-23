# core / host/readingperistyle2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Readingperistyle2Host` class，`core/host/readingperistyle2/Readingperistyle2Host.kt:16`，文件 160 行 —— 周柱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数  遮荫钳制、 在廊人数封顶落地与满廊判定收口在本类，接线侧只能发
- `PeristyleSpec` data class，`core/host/readingperistyle2/Readingperistyle2Model.kt:14`，文件 76 行 ⚠同名2处 —— 周柱廊规格（不可变，外部只读）。 @property columnCount 廊柱数（容人档），钳到 [2, 64]（判据①）。 @prop
- `PeristyleState` data class，`core/host/readingperistyle2/Readingperistyle2Model.kt:26`，文件 76 行 ⚠同名2处 —— 周柱廊状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `Readingperistyle2Event` sealed interface，`core/host/readingperistyle2/Readingperistyle2Model.kt:33`，文件 76 行 —— 事件封闭集合：周柱廊发动作，进出  遮荫规则收口在 [Readingperistyle2Host]。 *
- `PeristyleMark` enum class，`core/host/readingperistyle2/Readingperistyle2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  满廊达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `PeristyleStage` enum class，`core/host/readingperistyle2/Readingperistyle2Model.kt:70`，文件 76 行 —— 宿主四态：Open（廊空待入） Walking（有人未达满廊） Crowded（满廊） Closed（已复位）。 *
- `Readingperistyle2Stats` data class，`core/host/readingperistyle2/Readingperistyle2Stats.kt:13`，文件 69 行 —— 周柱廊统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
