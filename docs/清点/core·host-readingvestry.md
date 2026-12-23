# core / host/readingvestry 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingvestryHost` class，`core/host/readingvestry/ReadingvestryHost.kt:23`，文件 249 行 —— 阅读圣器室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册函  密存钳制、 珍藏度折算与霉变判定收口在本类，接线侧只能发事
- `VestrySpec` data class，`core/host/readingvestry/ReadingvestryModel.kt:14`，文件 73 行 —— 圣器室规格（不可变，外部只读）。 @property codexCount 册函数，钳到 [1, 120]（判据①）。 @property 
- `VestryState` data class，`core/host/readingvestry/ReadingvestryModel.kt:26`，文件 73 行 —— 圣器室状态快照（不可变，外部只读）。 @property spec 当前圣器室规格；未设册函时册数恒下限 1、等级恒 0（判据⑥ Empty
- `ReadingvestryEvent` sealed interface，`core/host/readingvestry/ReadingvestryModel.kt:33`，文件 73 行 —— 事件封闭集合：圣器室发动作，册函  密存规则收口在 [ReadingvestryHost]。 *
- `ReadingvestryMark` enum class，`core/host/readingvestry/ReadingvestryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  霉变  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingvestryStage` enum class，`core/host/readingvestry/ReadingvestryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  mouldy） Empty（未设册函） Failed。 *
- `ReadingvestryStats` data class，`core/host/readingvestry/ReadingvestryStats.kt:12`，文件 36 行 —— 阅读圣器室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
