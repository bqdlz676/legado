# core / host/shelfplinth2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Shelfplinth2Host` class，`core/host/shelfplinth2/Shelfplinth2Host.kt:16`，文件 199 行 —— 勒脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，基底高  步数钳制、 托底度折算与落定达成判定收口在本类，接线侧只能发事
- `PlinthSpec` data class，`core/host/shelfplinth2/Shelfplinth2Model.kt:14`，文件 76 行 ⚠同名3处 —— 勒脚规格（不可变，外部只读）。 @property baseHeight 基底高归一值，钳到 [0, 1]（判据①）。 @property 
- `PlinthState` data class，`core/host/shelfplinth2/Shelfplinth2Model.kt:26`，文件 76 行 ⚠同名3处 —— 勒脚状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property f
- `Shelfplinth2Event` sealed interface，`core/host/shelfplinth2/Shelfplinth2Model.kt:33`，文件 76 行 —— 事件封闭集合：勒脚发动作，基底高  步数  落定规则收口在 [Shelfplinth2Host]。 *
- `PlinthMark` enum class，`core/host/shelfplinth2/Shelfplinth2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  落定达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `PlinthStage` enum class，`core/host/shelfplinth2/Shelfplinth2Model.kt:70`，文件 76 行 —— 宿主四态：Loose（散置未铺） Bedded（已调参未落定） Set（落定达成） Reset（已复位）。 *
- `Shelfplinth2Stats` data class，`core/host/shelfplinth2/Shelfplinth2Stats.kt:13`，文件 69 行 —— 勒脚统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费
