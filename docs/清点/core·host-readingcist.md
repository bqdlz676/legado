# core / host/readingcist 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcistHost` class，`core/host/readingcist/ReadingcistHost.kt:20`，文件 246 行 —— 石箱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，箱格与层数 钳制、可达度折算与深埋判定收口在本类，接线侧只能发事件不能就
- `CistSpec` data class，`core/host/readingcist/ReadingcistModel.kt:14`，文件 73 行 —— 石箱规格（不可变，外部只读）。 @property boxSlots 箱格数，钳到 [1, 120]（判据①）。 @property sea
- `CistState` data class，`core/host/readingcist/ReadingcistModel.kt:26`，文件 73 行 —— 石箱状态快照（不可变，外部只读）。 @property spec 当前规格；未设箱格时箱格取下限、层数取下限（判据⑥ Empty）。 @pr
- `ReadingcistEvent` sealed interface，`core/host/readingcist/ReadingcistModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，石箱规则收口在 [ReadingcistHost]。 *
- `ReadingcistMark` enum class，`core/host/readingcist/ReadingcistModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  深埋  同参幂等  拒入  非法输入进 Failed。 *
- `ReadingcistStage` enum class，`core/host/readingcist/ReadingcistModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  buried） Empty（未设箱格） Failed。 *
- `ReadingcistStats` data class，`core/host/readingcist/ReadingcistStats.kt:12`，文件 36 行 —— 石箱统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
