# core / host/readingpergula 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpergulaHost` class，`core/host/readingpergula/ReadingpergulaHost.kt:22`，文件 255 行 —— 阅读前廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊柱与跨距 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件
- `PergulaSpec` data class，`core/host/readingpergula/ReadingpergulaModel.kt:14`，文件 73 行 —— 前廊规格（不可变，外部只读）。 @property colonnade 廊柱数，钳到 [2, 40]（判据①）。 @property eav
- `PergulaState` data class，`core/host/readingpergula/ReadingpergulaModel.kt:26`，文件 73 行 —— 前廊状态快照（不可变，外部只读）。 @property spec 当前前廊规格；无廊况时廊柱恒 2、跨距恒 0.5（判据⑥ Empty 口径
- `ReadingpergulaEvent` sealed interface，`core/host/readingpergula/ReadingpergulaModel.kt:33`，文件 73 行 —— 事件封闭集合：封面侧发动作，前廊规则收口在 [ReadingpergulaHost]。 *
- `ReadingpergulaMark` enum class，`core/host/readingpergula/ReadingpergulaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  漏光置位  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpergulaStage` enum class，`core/host/readingpergula/ReadingpergulaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  leaking） Empty（未设廊柱） Failed。 *
- `ReadingpergulaStats` data class，`core/host/readingpergula/ReadingpergulaStats.kt:12`，文件 36 行 —— 阅读前廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
