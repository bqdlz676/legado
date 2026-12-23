# core / host/readingmuniment 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingmunimentHost` class，`core/host/readingmuniment/ReadingmunimentHost.kt:17`，文件 246 行 —— 阅读契券库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，契箱数与等级 钳制、防护严密折算与锈蚀判定收口在本类，接线侧只能发
- `MunimentSpec` data class，`core/host/readingmuniment/ReadingmunimentModel.kt:14`，文件 73 行 —— 契券库规格（不可变，外部只读）。 @property chestCount 契箱数，钳到 [1, 80]（判据①）。 @property s
- `MunimentState` data class，`core/host/readingmuniment/ReadingmunimentModel.kt:26`，文件 73 行 —— 契券库状态快照（不可变，外部只读）。 @property spec 当前规格；未设契箱时契箱取下限、等级取下限（判据⑥ Empty）。 @p
- `ReadingmunimentEvent` sealed interface，`core/host/readingmuniment/ReadingmunimentModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，契券规则收口在 [ReadingmunimentHost]。 *
- `ReadingmunimentMark` enum class，`core/host/readingmuniment/ReadingmunimentModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  锈蚀  同参幂等  拒入  非法输入进 Failed。 *
- `ReadingmunimentStage` enum class，`core/host/readingmuniment/ReadingmunimentModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  corroded） Empty（未设契箱） Failed。 *
- `ReadingmunimentStats` data class，`core/host/readingmuniment/ReadingmunimentStats.kt:12`，文件 36 行 —— 契券库统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
