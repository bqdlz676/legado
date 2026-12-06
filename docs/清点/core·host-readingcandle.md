# core / host/readingcandle 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcandleHost` class，`core/host/readingcandle/ReadingcandleHost.kt:22`，文件 179 行 —— 读数烛状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，燃烧规则收口在 本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
- `CandleSpec` data class，`core/host/readingcandle/ReadingcandleModel.kt:14`，文件 70 行 —— 蜡烛规格（不可变，外部只读）。 @property totalMinutes 总时长分钟；≤ 0 蜡烛不可用（判据①）。 @property
- `CandleState` data class，`core/host/readingcandle/ReadingcandleModel.kt:26`，文件 70 行 —— 读数烛状态快照（不可变，外部只读）。 @property spec 当前蜡烛规格。 @property remainingRatio 剩余比
- `ReadingcandleEvent` sealed interface，`core/host/readingcandle/ReadingcandleModel.kt:33`，文件 70 行 —— 事件封闭集合：阅读侧发动作，燃烧规则收口在 [ReadingcandleHost]。 *
- `ReadingcandleMark` enum class，`core/host/readingcandle/ReadingcandleModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  越界钳制  将尽提示  空态拒入  非法输入进 Failed。 *
- `ReadingcandleStage` enum class，`core/host/readingcandle/ReadingcandleModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  nearly） Empty（未设总时长） Failed。 *
- `ReadingcandleStats` data class，`core/host/readingcandle/ReadingcandleStats.kt:12`，文件 34 行 —— 读数烛统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
