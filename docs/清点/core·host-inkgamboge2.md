# core / host/inkgamboge2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Inkgamboge2Host` class，`core/host/inkgamboge2/Inkgamboge2Host.kt:17`，文件 246 行 —— 藤黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制、亮度折算 与溶开  发亮判定收口在本类，接线侧只能发事件不能
- `Gamboge2Spec` data class，`core/host/inkgamboge2/Inkgamboge2Model.kt:14`，文件 73 行 —— 藤黄墨规格（不可变，外部只读）。 @property resinRatio 树脂比，钳到 [0, 1]，越界计 clamped（判据①）。 
- `Gamboge2State` data class，`core/host/inkgamboge2/Inkgamboge2Model.kt:26`，文件 73 行 —— 藤黄墨状态快照（不可变，外部只读）。 @property spec 当前规格。 @property brightness 明黄亮度 = mi
- `Inkgamboge2Event` sealed interface，`core/host/inkgamboge2/Inkgamboge2Model.kt:33`，文件 73 行 —— 事件封闭集合：调墨发动作，比例钳制与溶开  发亮判定规则收口在 [Inkgamboge2Host]。 *
- `Gamboge2Mark` enum class，`core/host/inkgamboge2/Inkgamboge2Model.kt:49`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发亮  同参幂等  非有限输入拒入。 *
- `Gamboge2Stage` enum class，`core/host/inkgamboge2/Inkgamboge2Model.kt:67`，文件 73 行 —— 宿主四态：Dry（未溶开） Mixed（溶开未发亮） Bright（发亮） Reset（复位后）。 *
- `Inkgamboge2Stats` data class，`core/host/inkgamboge2/Inkgamboge2Stats.kt:12`，文件 64 行 —— 藤黄墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
