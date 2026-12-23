# core / host/readingbartizan 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingbartizanHost` class，`core/host/readingbartizan/ReadingbartizanHost.kt:23`，文件 260 行 —— 阅读角楼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，悬挑  望孔钳制、 瞭望视野折算与孤悬判定收口在本类，接线侧只能发事
- `BartizanSpec` data class，`core/host/readingbartizan/ReadingbartizanModel.kt:14`，文件 73 行 —— 角楼规格（不可变，外部只读）。 @property corbelProjectionDp 楼体悬挑（dp），钳到 [100, 700]（判据
- `BartizanState` data class，`core/host/readingbartizan/ReadingbartizanModel.kt:26`，文件 73 行 —— 角楼状态快照（不可变，外部只读）。 @property spec 当前角楼规格；未设悬挑时悬挑恒 0、望孔 0（判据⑥ Empty 口径）。
- `ReadingbartizanEvent` sealed interface，`core/host/readingbartizan/ReadingbartizanModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读角楼发动作，悬挑  望孔规则收口在 [ReadingbartizanHost]。 *
- `ReadingbartizanMark` enum class，`core/host/readingbartizan/ReadingbartizanModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  孤悬  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingbartizanStage` enum class，`core/host/readingbartizan/ReadingbartizanModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  precarious） Empty（未设悬挑） Failed。 *
- `ReadingbartizanStats` data class，`core/host/readingbartizan/ReadingbartizanStats.kt:12`，文件 36 行 —— 阅读角楼统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
