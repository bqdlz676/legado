# core / host/readingpalaestra 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpalaestraHost` class，`core/host/readingpalaestra/ReadingpalaestraHost.kt:26`，文件 249 行 —— 阅读练身院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈长  层数钳制、 张力折算与曝晒判定收口在本类，接线侧只能发事件
- `PalaestraSpec` data class，`core/host/readingpalaestra/ReadingpalaestraModel.kt:14`，文件 73 行 —— 练身院规格（不可变，外部只读）。 @property trackLengthM 跑道圈长（m），钳到 [60, 400]（判据①）。 @pr
- `PalaestraState` data class，`core/host/readingpalaestra/ReadingpalaestraModel.kt:26`，文件 73 行 —— 练身院状态快照（不可变，外部只读）。 @property spec 当前练身院规格；未设跑道时圈长恒 0、层数恒 0（判据⑥ Empty 口
- `ReadingpalaestraEvent` sealed interface，`core/host/readingpalaestra/ReadingpalaestraModel.kt:33`，文件 73 行 —— 事件封闭集合：练身院发动作，观演规则收口在 [ReadingpalaestraHost]。 *
- `ReadingpalaestraMark` enum class，`core/host/readingpalaestra/ReadingpalaestraModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  曝晒  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpalaestraStage` enum class，`core/host/readingpalaestra/ReadingpalaestraModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sunbaked） Empty（未设跑道） Failed。 *
- `ReadingpalaestraStats` data class，`core/host/readingpalaestra/ReadingpalaestraStats.kt:12`，文件 36 行 —— 阅读练身院统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
