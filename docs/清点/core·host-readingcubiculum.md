# core / host/readingcubiculum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingcubiculumHost` class，`core/host/readingcubiculum/ReadingcubiculumHost.kt:23`，文件 258 行 —— 阅读卧房状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，榻位  窗洞钳制、 静读私密折算与闷气判定收口在本类，接线侧只能发事
- `CubiculumSpec` data class，`core/host/readingcubiculum/ReadingcubiculumModel.kt:14`，文件 73 行 ⚠同名2处 —— 阅读卧房规格（不可变，外部只读）。 @property couchCount 榻位数，钳到 [1, 4]（判据①）。 @property w
- `CubiculumState` data class，`core/host/readingcubiculum/ReadingcubiculumModel.kt:26`，文件 73 行 ⚠同名2处 —— 阅读卧房状态快照（不可变，外部只读）。 @property spec 当前规格；未设榻位时榻位数恒下限 1、窗洞数恒下限 0（判据⑥ Emp
- `ReadingcubiculumEvent` sealed interface，`core/host/readingcubiculum/ReadingcubiculumModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读卧房发动作，榻位  窗洞规则收口在 [ReadingcubiculumHost]。 *
- `ReadingcubiculumMark` enum class，`core/host/readingcubiculum/ReadingcubiculumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  闷气  同参幂等  空态拒入  预留非有限输入进 Failed。 *
- `ReadingcubiculumStage` enum class，`core/host/readingcubiculum/ReadingcubiculumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stuffy） Empty（未设榻位） Failed。 *
- `ReadingcubiculumStats` data class，`core/host/readingcubiculum/ReadingcubiculumStats.kt:12`，文件 36 行 —— 阅读卧房统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
