# core / host/readingcloister2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Readingcloister2Host` class，`core/host/readingcloister2/Readingcloister2Host.kt:23`，文件 257 行 —— 阅读双廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊距  连桥数钳制、 连通度折算与绕远判定收口在本类，接线侧只能发事
- `Cloister2Spec` data class，`core/host/readingcloister2/Readingcloister2Model.kt:14`，文件 73 行 —— 双廊规格（不可变，外部只读）。 @property corridorGapDp 双廊间距（dp），钳到 [400, 2000]（判据①）。 
- `Cloister2State` data class，`core/host/readingcloister2/Readingcloister2Model.kt:26`，文件 73 行 —— 双廊状态快照（不可变，外部只读）。 @property spec 当前双廊规格；未设廊距时间距恒 0、连桥数恒 0（判据⑥ Empty 口径
- `Readingcloister2Event` sealed interface，`core/host/readingcloister2/Readingcloister2Model.kt:33`，文件 73 行 —— 事件封闭集合：阅读双廊发动作，廊距  连桥数规则收口在 [Readingcloister2Host]。 *
- `Readingcloister2Mark` enum class，`core/host/readingcloister2/Readingcloister2Model.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  绕远  同参幂等  空态拒入  非有限输入进 Failed。 *
- `Readingcloister2Stage` enum class，`core/host/readingcloister2/Readingcloister2Model.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  detour） Empty（未设廊距） Failed。 *
- `Readingcloister2Stats` data class，`core/host/readingcloister2/Readingcloister2Stats.kt:12`，文件 36 行 —— 阅读双廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
