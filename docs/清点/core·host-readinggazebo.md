# core / host/readinggazebo 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinggazeboHost` class，`core/host/readinggazebo/ReadinggazeboHost.kt:22`，文件 240 行 —— 阅读凉亭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，亭宽  柱距钳制、 通透度折算与穿风判定收口在本类，接线侧只能发事件
- `GazeboSpec` data class，`core/host/readinggazebo/ReadinggazeboModel.kt:14`，文件 73 行 —— 凉亭规格（不可变，外部只读）。 @property pavilionDp 亭宽（dp），钳到 [300, 1200]（判据①）。 @prop
- `GazeboState` data class，`core/host/readinggazebo/ReadinggazeboModel.kt:26`，文件 73 行 —— 凉亭状态快照（不可变，外部只读）。 @property spec 当前凉亭规格；未设亭宽时亭宽恒 0、柱距 0（判据⑥ Empty 口径）。
- `ReadinggazeboEvent` sealed interface，`core/host/readinggazebo/ReadinggazeboModel.kt:33`，文件 73 行 —— 事件封闭集合：凉亭发动作，亭宽  柱距钳制、通透与穿风判定收口在 [ReadinggazeboHost]。 *
- `ReadinggazeboMark` enum class，`core/host/readinggazebo/ReadinggazeboModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  穿风  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadinggazeboStage` enum class，`core/host/readinggazebo/ReadinggazeboModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  drafty） Empty（未设亭宽） Failed。 *
- `ReadinggazeboStats` data class，`core/host/readinggazebo/ReadinggazeboStats.kt:12`，文件 36 行 —— 阅读凉亭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
