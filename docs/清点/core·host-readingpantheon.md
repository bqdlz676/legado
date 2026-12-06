# core / host/readingpantheon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpantheonHost` class，`core/host/readingpantheon/ReadingpantheonHost.kt:17`，文件 257 行 —— 阅读诸贤圆厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，壁龛钳制、 庄重折算与失衡判定收口在本类，接线侧只能发事件不能就
- `PantheonSpec` data class，`core/host/readingpantheon/ReadingpantheonModel.kt:14`，文件 73 行 —— 圆厅规格（不可变，外部只读）。 @property nicheCount 壁龛数，钳到 [4, 32]（判据①）。 @property oc
- `PantheonState` data class，`core/host/readingpantheon/ReadingpantheonModel.kt:26`，文件 73 行 —— 圆厅状态快照（不可变，外部只读）。 @property spec 当前规格；未设壁龛时数恒 0、口径 0（判据⑥ Empty 口径）。 @p
- `ReadingpantheonEvent` sealed interface，`core/host/readingpantheon/ReadingpantheonModel.kt:33`，文件 73 行 —— 事件封闭集合：圆厅发动作，穹顶规则收口在 [ReadingpantheonHost]。 *
- `ReadingpantheonMark` enum class，`core/host/readingpantheon/ReadingpantheonModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  失衡  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpantheonStage` enum class，`core/host/readingpantheon/ReadingpantheonModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  unbalanced） Empty（未设壁龛） Failed。 *
- `ReadingpantheonStats` data class，`core/host/readingpantheon/ReadingpantheonStats.kt:12`，文件 36 行 —— 阅读诸贤圆厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
