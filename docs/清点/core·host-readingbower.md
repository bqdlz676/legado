# core / host/readingbower 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingbowerHost` class，`core/host/readingbower/ReadingbowerHost.kt:24`，文件 248 行 —— 阅读凉棚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，荫蔽率与闷热 规则收口在本类，接线侧只能发事件不能就地改状态；适用条
- `BowerSpec` data class，`core/host/readingbower/ReadingbowerModel.kt:14`，文件 73 行 —— 凉棚规格（不可变，外部只读）。 @property frameHeightDp 棚架高 dp，钳到 [300, 1200]（判据①）。 @p
- `BowerState` data class，`core/host/readingbower/ReadingbowerModel.kt:26`，文件 73 行 —— 凉棚状态快照（不可变，外部只读）。 @property spec 当前凉棚规格；未设棚高时棚高取下限、遮度取下限（判据⑥ Empty）。 @
- `ReadingbowerEvent` sealed interface，`core/host/readingbower/ReadingbowerModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，凉棚规则收口在 [ReadingbowerHost]。 *
- `ReadingbowerMark` enum class，`core/host/readingbower/ReadingbowerModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  闷热  同参幂等  拒入  非有限输入进 Failed。 *
- `ReadingbowerStage` enum class，`core/host/readingbower/ReadingbowerModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stuffy） Empty（未设棚高） Failed。 *
- `ReadingbowerStats` data class，`core/host/readingbower/ReadingbowerStats.kt:12`，文件 36 行 —— 阅读凉棚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
