# core / host/readingcasement 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcasementHost` class，`core/host/readingcasement/ReadingcasementHost.kt:23`，文件 232 行 —— 窗扇状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，通风与逆光 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
- `CasementSpec` data class，`core/host/readingcasement/ReadingcasementModel.kt:14`，文件 73 行 —— 窗扇规格（不可变，外部只读）。 @property sashWidthDp 扇宽（dp），钳到 [300, 1200]（判据①）。 @pro
- `CasementState` data class，`core/host/readingcasement/ReadingcasementModel.kt:26`，文件 73 行 —— 窗扇状态快照（不可变，外部只读）。 @property spec 当前窗扇规格；未设扇宽时扇宽取下限、角度取下限（判据⑥ Empty）。 @
- `ReadingcasementEvent` sealed interface，`core/host/readingcasement/ReadingcasementModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，窗扇规则收口在 [ReadingcasementHost]。 *
- `ReadingcasementMark` enum class，`core/host/readingcasement/ReadingcasementModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  逆光  同参幂等  拒入  非有限输入进 Failed。 *
- `ReadingcasementStage` enum class，`core/host/readingcasement/ReadingcasementModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  backlit） Empty（未设扇宽） Failed。 *
- `ReadingcasementStats` data class，`core/host/readingcasement/ReadingcasementStats.kt:12`，文件 36 行 —— 窗扇统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
