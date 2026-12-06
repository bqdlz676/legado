# core / host/readingatrium2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Readingatrium2Host` class，`core/host/readingatrium2/Readingatrium2Host.kt:16`，文件 150 行 —— 中庭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，在席人数上下限、 天窗钳制与登顶判定收口在本类，接线侧只能发事件不能就地
- `AtriumSpec` data class，`core/host/readingatrium2/Readingatrium2Model.kt:14`，文件 81 行 ⚠同名2处 —— 中庭规格（不可变，外部只读）。 @property floorLevels 楼层数，构造时校验 ∈ [1, 30]（判据①）。 @prope
- `AtriumState` data class，`core/host/readingatrium2/Readingatrium2Model.kt:31`，文件 81 行 ⚠同名2处 —— 中庭状态快照（不可变，外部只读）。 @property spec 当前规格。 @property occupied 在席楼层人数，钳到 [0
- `AtriumEvent` sealed class，`core/host/readingatrium2/Readingatrium2Model.kt:38`，文件 81 行 —— 事件封闭集合：中庭发动作，登楼  下楼  天窗  封闭规则收口在 [Readingatrium2Host]。 *
- `AtriumMark` enum class，`core/host/readingatrium2/Readingatrium2Model.kt:54`，文件 81 行 —— 本包内收口标记：常规接受  越界钳制  到达顶层  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `AtriumStage` enum class，`core/host/readingatrium2/Readingatrium2Model.kt:75`，文件 81 行 —— 宿主四态：Ground（落地） Ascending（登楼途中） Top（登顶） Sealed（已封闭复位）。 *
- `Readingatrium2Stats` data class，`core/host/readingatrium2/Readingatrium2Stats.kt:13`，文件 69 行 —— 中庭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
