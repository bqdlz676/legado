# core / host/shelfstring 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfstringHost` class，`core/host/shelfstring/ShelfstringHost.kt:23`，文件 232 行 —— 拉线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，抗摆动与松弛 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：
- `StringSpec` data class，`core/host/shelfstring/ShelfstringModel.kt:14`，文件 73 行 —— 拉线规格（不可变，外部只读）。 @property wireDiameterMm 线径（毫米），钳到 [0.5, 4]（判据①）。 @pro
- `StringState` data class，`core/host/shelfstring/ShelfstringModel.kt:26`，文件 73 行 —— 拉线状态快照（不可变，外部只读）。 @property spec 当前拉线规格；未设线径时线径取下限、张力取下限（判据⑥ Empty）。 @
- `ShelfstringEvent` sealed interface，`core/host/shelfstring/ShelfstringModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，拉线规则收口在 [ShelfstringHost]。 *
- `ShelfstringMark` enum class，`core/host/shelfstring/ShelfstringModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  松弛  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelfstringStage` enum class，`core/host/shelfstring/ShelfstringModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  slack） Empty（未设线径） Failed。 *
- `ShelfstringStats` data class，`core/host/shelfstring/ShelfstringStats.kt:12`，文件 36 行 —— 拉线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
