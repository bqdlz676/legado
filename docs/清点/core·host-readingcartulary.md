# core / host/readingcartulary 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcartularyHost` class，`core/host/readingcartulary/ReadingcartularyHost.kt:17`，文件 249 行 —— 阅读档案室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，卷宗  索引钳制、 调阅效率折算与失序判定收口在本类，接线侧只能发
- `CartularySpec` data class，`core/host/readingcartulary/ReadingcartularyModel.kt:14`，文件 73 行 —— 档案室规格（不可变，外部只读）。 @property charterCount 卷宗数，钳到 [10, 5000]（判据①）。 @prope
- `CartularyState` data class，`core/host/readingcartulary/ReadingcartularyModel.kt:26`，文件 73 行 —— 档案室状态快照（不可变，外部只读）。 @property spec 当前档案室规格；未设卷宗时卷宗恒 0、索引深恒 0（判据⑥ Empty 
- `ReadingcartularyEvent` sealed interface，`core/host/readingcartulary/ReadingcartularyModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读档案室发动作，调阅规则收口在 [ReadingcartularyHost]。 *
- `ReadingcartularyMark` enum class，`core/host/readingcartulary/ReadingcartularyModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  失序  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcartularyStage` enum class，`core/host/readingcartulary/ReadingcartularyModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  disordered） Empty（未设卷宗） Failed。 *
- `ReadingcartularyStats` data class，`core/host/readingcartulary/ReadingcartularyStats.kt:12`，文件 36 行 —— 阅读档案室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
