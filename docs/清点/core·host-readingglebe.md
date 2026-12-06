# core / host/readingglebe 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingglebeHost` class，`core/host/readingglebe/ReadingglebeHost.kt:23`，文件 245 行 —— 阅读园地状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，地块数  日照时数钳制、 氛围折算与贫瘠判定收口在本类，接线侧只能发
- `GlebeSpec` data class，`core/host/readingglebe/ReadingglebeModel.kt:15`，文件 74 行 —— 园地规格（不可变，外部只读）。 @property plotCount 地块数，钳到 [1, 16]（判据①）。 @property sun
- `GlebeState` data class，`core/host/readingglebe/ReadingglebeModel.kt:27`，文件 74 行 —— 园地状态快照（不可变，外部只读）。 @property spec 当前园地规格；未设地块数时块数取下限、日照取下限（判据⑥ Empty）。 
- `ReadingglebeEvent` sealed interface，`core/host/readingglebe/ReadingglebeModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，园地规则收口在 [ReadingglebeHost]。 *
- `GlebeMark` enum class，`core/host/readingglebe/ReadingglebeModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  贫瘠  同参幂等  拒入  非有限输入进 Failed。 *
- `GlebeStage` enum class，`core/host/readingglebe/ReadingglebeModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  barren） Empty（未设地块数） Failed。 *
- `ReadingglebeStats` data class，`core/host/readingglebe/ReadingglebeStats.kt:12`，文件 36 行 —— 阅读园地统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
