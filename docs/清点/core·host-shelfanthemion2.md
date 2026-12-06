# core / host/shelfanthemion2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Shelfanthemion2Host` class，`core/host/shelfanthemion2/Shelfanthemion2Host.kt:16`，文件 199 行 —— 棕叶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，叶幅  瓣数钳制、 绽放度折算与绽放达成判定收口在本类，接线侧只能发事
- `AnthemionSpec` data class，`core/host/shelfanthemion2/Shelfanthemion2Model.kt:14`，文件 76 行 ⚠同名2处 —— 棕叶饰规格（不可变，外部只读）。 @property leafSpan 叶幅归一值，钳到 [0, 1]（判据①）。 @property pe
- `AnthemionState` data class，`core/host/shelfanthemion2/Shelfanthemion2Model.kt:26`，文件 76 行 ⚠同名2处 —— 棕叶饰状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `Shelfanthemion2Event` sealed interface，`core/host/shelfanthemion2/Shelfanthemion2Model.kt:33`，文件 76 行 —— 事件封闭集合：棕叶饰发动作，叶幅  瓣数  展开规则收口在 [Shelfanthemion2Host]。 *
- `AnthemionMark` enum class，`core/host/shelfanthemion2/Shelfanthemion2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  绽放达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `AnthemionStage` enum class，`core/host/shelfanthemion2/Shelfanthemion2Model.kt:70`，文件 76 行 —— 宿主四态：Bud（初蕾未展） Unfolding（已调参未达绽放） Bloomed（绽放达成） Reset（已复位）。 *
- `Shelfanthemion2Stats` data class，`core/host/shelfanthemion2/Shelfanthemion2Stats.kt:13`，文件 69 行 —— 棕叶饰统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
