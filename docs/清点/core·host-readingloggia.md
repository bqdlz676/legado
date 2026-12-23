# core / host/readingloggia 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingloggiaHost` class，`core/host/readingloggia/ReadingloggiaHost.kt:23`，文件 232 行 —— 阅读凉廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雨天可用度与飘雨 规则收口在本类，接线侧只能发事件不能就地改状态；适
- `LoggiaSpec` data class，`core/host/readingloggia/ReadingloggiaModel.kt:15`，文件 74 行 —— 凉廊规格（不可变，外部只读）。 @property bayWidthDp 廊开间宽（dp），钳到 [300, 1200]（判据①）。 @pr
- `LoggiaState` data class，`core/host/readingloggia/ReadingloggiaModel.kt:27`，文件 74 行 —— 凉廊状态快照（不可变，外部只读）。 @property spec 当前凉廊规格；未设开间时宽取下限、出挑取下限（判据⑥ Empty）。 @p
- `ReadingloggiaEvent` sealed interface，`core/host/readingloggia/ReadingloggiaModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，凉廊规则收口在 [ReadingloggiaHost]。 *
- `LoggiaMark` enum class，`core/host/readingloggia/ReadingloggiaModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  飘雨  同参幂等  拒入  非有限输入进 Failed。 *
- `LoggiaStage` enum class，`core/host/readingloggia/ReadingloggiaModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  splashed） Empty（未设开间） Failed。 *
- `ReadingloggiaStats` data class，`core/host/readingloggia/ReadingloggiaStats.kt:12`，文件 36 行 —— 阅读凉廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
