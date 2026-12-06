# core / host/readingthermopolium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingthermopoliumHost` class，`core/host/readingthermopolium/ReadingthermopoliumHost.kt:26`，文件 259 行 —— 阅读酒食店状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，酒瓮  吧台钳制、 坐饮热度折算与拥挤判定收口在本类，接线侧只能发
- `ThermopoliumSpec` data class，`core/host/readingthermopolium/ReadingthermopoliumModel.kt:14`，文件 73 行 —— 酒食店规格（不可变，外部只读）。 @property jarCount 酒瓮数，钳到 [2, 60]（判据①）。 @property cou
- `ThermopoliumState` data class，`core/host/readingthermopolium/ReadingthermopoliumModel.kt:26`，文件 73 行 —— 酒食店状态快照（不可变，外部只读）。 @property spec 当前酒食店规格；未设酒瓮时瓮数恒 2、吧台恒 6000（判据⑥ Empt
- `ReadingthermopoliumEvent` sealed interface，`core/host/readingthermopolium/ReadingthermopoliumModel.kt:33`，文件 73 行 —— 事件封闭集合：酒食店发动作，酒瓮  吧台规则收口在 [ReadingthermopoliumHost]。 *
- `ReadingthermopoliumMark` enum class，`core/host/readingthermopolium/ReadingthermopoliumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拥挤  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingthermopoliumStage` enum class，`core/host/readingthermopolium/ReadingthermopoliumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  jammed） Empty（未设酒瓮） Failed。 *
- `ReadingthermopoliumStats` data class，`core/host/readingthermopolium/ReadingthermopoliumStats.kt:12`，文件 36 行 —— 阅读酒食店统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
