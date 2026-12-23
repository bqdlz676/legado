# core / host/inkapricot 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkapricotHost` class，`core/host/inkapricot/InkapricotHost.kt:24`，文件 261 行 —— 墨杏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，果数  墨密钳制、 疏密折算与堆叠判定收口在本类，接线侧只能发事件不能就
- `ApricotSpec` data class，`core/host/inkapricot/InkapricotModel.kt:14`，文件 73 行 —— 墨杏规格（不可变，外部只读）。 @property fruitCount 杏果数，钳到 [1, 12]（判据①）。 @property do
- `ApricotState` data class，`core/host/inkapricot/InkapricotModel.kt:26`，文件 73 行 —— 墨杏状态快照（不可变，外部只读）。 @property spec 当前墨杏规格；未设杏果时果数恒 0、墨密恒 0（判据⑥ Empty 口径）
- `InkapricotEvent` sealed interface，`core/host/inkapricot/InkapricotModel.kt:33`，文件 73 行 —— 事件封闭集合：墨杏发动作，果数  墨密规则收口在 [InkapricotHost]。 *
- `InkapricotMark` enum class，`core/host/inkapricot/InkapricotModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  堆叠  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkapricotStage` enum class，`core/host/inkapricot/InkapricotModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  piled） Empty（未设杏果） Failed。 *
- `InkapricotStats` data class，`core/host/inkapricot/InkapricotStats.kt:12`，文件 36 行 —— 墨杏统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
