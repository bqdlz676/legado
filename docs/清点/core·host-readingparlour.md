# core / host/readingparlour 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingparlourHost` class，`core/host/readingparlour/ReadingparlourHost.kt:26`，文件 257 行 —— 会客室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座椅  茶叙钳制、 谈兴折算与冷场判定收口在本类，接线侧只能发事件不能
- `ParlourSpec` data class，`core/host/readingparlour/ReadingparlourModel.kt:14`，文件 73 行 —— 会客室规格（不可变，外部只读）。 @property chairs 座椅数，钳到 [2, 24]（判据①）。 @property teaHo
- `ParlourState` data class，`core/host/readingparlour/ReadingparlourModel.kt:26`，文件 73 行 —— 会客室状态快照（不可变，外部只读）。 @property spec 当前会客室规格；未设座椅时座椅恒 2、茶叙恒 0（判据⑥ Empty 口
- `ReadingparlourEvent` sealed interface，`core/host/readingparlour/ReadingparlourModel.kt:33`，文件 73 行 —— 事件封闭集合：会客室发动作，茶叙规则收口在 [ReadingparlourHost]。 *
- `ReadingparlourMark` enum class，`core/host/readingparlour/ReadingparlourModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  冷场  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingparlourStage` enum class，`core/host/readingparlour/ReadingparlourModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  chill） Empty（未设座椅） Failed。 *
- `ReadingparlourStats` data class，`core/host/readingparlour/ReadingparlourStats.kt:12`，文件 36 行 —— 会客室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
