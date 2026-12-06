# core / host/readingodeon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingodeonHost` class，`core/host/readingodeon/ReadingodeonHost.kt:23`，文件 254 行 —— 阅读音乐厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，包厢层数  开口宽度钳制、 听感包裹折算与混响判定收口在本类，接线
- `OdeonSpec` data class，`core/host/readingodeon/ReadingodeonModel.kt:14`，文件 73 行 —— 音乐厅规格（不可变，外部只读）。 @property boxTiers 包厢层数，钳到 [1, 5]（判据①）。 @property pro
- `OdeonState` data class，`core/host/readingodeon/ReadingodeonModel.kt:26`，文件 73 行 —— 音乐厅状态快照（不可变，外部只读）。 @property spec 当前规格；未设包厢时层数恒 1、开口宽度恒 4（判据⑥ Empty 口径
- `ReadingodeonEvent` sealed interface，`core/host/readingodeon/ReadingodeonModel.kt:33`，文件 73 行 —— 事件封闭集合：观演侧发动作，包厢层数  开口宽度规则收口在 [ReadingodeonHost]。 *
- `ReadingodeonMark` enum class，`core/host/readingodeon/ReadingodeonModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  混响过长  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingodeonStage` enum class，`core/host/readingodeon/ReadingodeonModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  reverberant） Empty（未设包厢） Failed。 *
- `ReadingodeonStats` data class，`core/host/readingodeon/ReadingodeonStats.kt:12`，文件 36 行 —— 阅读音乐厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
