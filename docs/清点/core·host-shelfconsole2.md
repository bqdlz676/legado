# core / host/shelfconsole2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Shelfconsole2Host` class，`core/host/shelfconsole2/Shelfconsole2Host.kt:17`，文件 220 行 —— 涡卷托座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度与卷草数 钳制、卷曲率折算与过卷判定收口在本类，接线侧只能发事件
- `Console2Spec` data class，`core/host/shelfconsole2/Shelfconsole2Model.kt:14`，文件 73 行 —— 涡卷托座规格（不可变，外部只读）。 @property voluteDepth 涡卷出挑深度，钳到 [0, 1]，越界计 clamped（判
- `Console2State` data class，`core/host/shelfconsole2/Shelfconsole2Model.kt:26`，文件 73 行 —— 托座状态快照（不可变，外部只读）。 @property spec 当前托座规格。 @property curl 卷曲率 = min(1, v
- `Shelfconsole2Event` sealed interface，`core/host/shelfconsole2/Shelfconsole2Model.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，深度  卷草数钳制与卷曲判定规则收口在 [Shelfconsole2Host]。 *
- `Console2Mark` enum class，`core/host/shelfconsole2/Shelfconsole2Model.kt:49`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  过卷  同参幂等  非有限输入拒入。 *
- `Console2Stage` enum class，`core/host/shelfconsole2/Shelfconsole2Model.kt:67`，文件 73 行 —— 宿主四态：Straight（未卷曲） Curled（卷曲未过卷） Overcurled（过卷） Reset（复位后）。 *
- `Shelfconsole2Stats` data class，`core/host/shelfconsole2/Shelfconsole2Stats.kt:12`，文件 64 行 —— 涡卷托座统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
