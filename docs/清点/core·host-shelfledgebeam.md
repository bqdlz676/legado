# core / host/shelfledgebeam 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfledgebeamHost` class，`core/host/shelfledgebeam/ShelfledgebeamHost.kt:23`，文件 232 行 —— 书架搁梁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挠度指数与加撑 规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `LedgeBeamSpec` data class，`core/host/shelfledgebeam/ShelfledgebeamModel.kt:14`，文件 73 行 —— 搁梁规格（不可变，外部只读）。 @property beamDepthMm 梁厚 mm，钳到 [12, 60]（判据①）。 @propert
- `LedgeBeamState` data class，`core/host/shelfledgebeam/ShelfledgebeamModel.kt:26`，文件 73 行 —— 搁梁状态快照（不可变，外部只读）。 @property spec 当前搁梁规格；未设梁厚时梁厚取下限、跨距取下限（判据⑥ Empty）。 @
- `ShelfledgebeamEvent` sealed interface，`core/host/shelfledgebeam/ShelfledgebeamModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，搁梁规则收口在 [ShelfledgebeamHost]。 *
- `ShelfledgebeamMark` enum class，`core/host/shelfledgebeam/ShelfledgebeamModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需加撑  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelfledgebeamStage` enum class，`core/host/shelfledgebeam/ShelfledgebeamModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needsProp） Empty（未设梁厚） Failed。 *
- `ShelfledgebeamStats` data class，`core/host/shelfledgebeam/ShelfledgebeamStats.kt:12`，文件 36 行 —— 书架搁梁统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
