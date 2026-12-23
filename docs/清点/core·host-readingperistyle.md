# core / host/readingperistyle 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingperistyleHost` class，`core/host/readingperistyle/ReadingperistyleHost.kt:23`，文件 259 行 —— 阅读列柱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数  柱粗比钳制、 节奏折算与遮景判定收口在本类，接线侧只能发事
- `PeristyleSpec` data class，`core/host/readingperistyle/ReadingperistyleModel.kt:14`，文件 73 行 ⚠同名2处 —— 列柱廊规格（不可变，外部只读）。 @property columnCount 柱数，钳到 [6, 40]（判据①）。 @property c
- `PeristyleState` data class，`core/host/readingperistyle/ReadingperistyleModel.kt:26`，文件 73 行 ⚠同名2处 —— 列柱廊状态快照（不可变，外部只读）。 @property spec 当前列柱廊规格；未设柱数时柱数恒 6、柱粗比恒 1（判据⑥ Empty 
- `ReadingperistyleEvent` sealed interface，`core/host/readingperistyle/ReadingperistyleModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读列柱廊发动作，柱数  柱粗比规则收口在 [ReadingperistyleHost]。 *
- `ReadingperistyleMark` enum class，`core/host/readingperistyle/ReadingperistyleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  遮景  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingperistyleStage` enum class，`core/host/readingperistyle/ReadingperistyleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  blocksView） Empty（未设柱数） Failed。 *
- `ReadingperistyleStats` data class，`core/host/readingperistyle/ReadingperistyleStats.kt:12`，文件 36 行 —— 阅读列柱廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
