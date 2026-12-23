# core / host/shelfvolute2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Shelfvolute2Host` class，`core/host/shelfvolute2/Shelfvolute2Host.kt:16`，文件 203 行 —— 涡卷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，松紧  圈数钳制、 紧实度折算与成紧判定收口在本类，接线侧只能发事件不能
- `VoluteSpec` data class，`core/host/shelfvolute2/Shelfvolute2Model.kt:14`，文件 81 行 ⚠同名2处 —— 涡卷规格（不可变，外部只读）。 @property coilTightness 缠卷松紧归一值，构造时校验 ∈ [0, 1]（判据①）。 @
- `VoluteState` data class，`core/host/shelfvolute2/Shelfvolute2Model.kt:31`，文件 81 行 ⚠同名2处 —— 涡卷状态快照（不可变，外部只读）。 @property spec 当前规格。 @property tightness 缠卷紧实度，按判据③折
- `VoluteEvent` sealed class，`core/host/shelfvolute2/Shelfvolute2Model.kt:38`，文件 81 行 —— 事件封闭集合：涡卷发动作，松紧  圈数  缠卷  复位规则收口在 [Shelfvolute2Host]。 *
- `VoluteMark` enum class，`core/host/shelfvolute2/Shelfvolute2Model.kt:54`，文件 81 行 —— 本包内收口标记：常规接受  越界钳制  缠卷成紧  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `VoluteStage` enum class，`core/host/shelfvolute2/Shelfvolute2Model.kt:75`，文件 81 行 —— 宿主四态：Coiled（初始） Winding（已调参或缠卷未成紧） Tight（缠卷成紧） Reset（已复位）。 *
- `Shelfvolute2Stats` data class，`core/host/shelfvolute2/Shelfvolute2Stats.kt:13`，文件 69 行 —— 涡卷统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
