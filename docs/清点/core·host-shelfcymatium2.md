# core / host/shelfcymatium2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Shelfcymatium2Host` class，`core/host/shelfcymatium2/Shelfcymatium2Host.kt:16`，文件 204 行 —— 反曲线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧弯深  卷挑档钳制、 浪形扫过度折算与扫过达成判定收口在本类，接线侧
- `CymatiumSpec` data class，`core/host/shelfcymatium2/Shelfcymatium2Model.kt:14`，文件 76 行 ⚠同名2处 —— 反曲线规格（不可变，外部只读）。 @property curveDepth 弧弯深归一值，钳到 [0, 1]（判据①）。 @property
- `CymatiumState` data class，`core/host/shelfcymatium2/Shelfcymatium2Model.kt:26`，文件 76 行 ⚠同名2处 —— 反曲线状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `CymatiumEvent` sealed interface，`core/host/shelfcymatium2/Shelfcymatium2Model.kt:33`，文件 76 行 —— 事件封闭集合：反曲线发动作，弧弯深  卷挑档  卷挑规则收口在 [Shelfcymatium2Host]。 *
- `CymatiumMark` enum class，`core/host/shelfcymatium2/Shelfcymatium2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  扫过达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `CymatiumStage` enum class，`core/host/shelfcymatium2/Shelfcymatium2Model.kt:70`，文件 76 行 —— 宿主四态：Plain（初始未调） Curved（已调参未达扫过） Swept（扫过达成） Reset（已复位）。 *
- `Shelfcymatium2Stats` data class，`core/host/shelfcymatium2/Shelfcymatium2Stats.kt:13`，文件 69 行 —— 反曲线统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
