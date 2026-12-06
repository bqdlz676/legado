# core / host/readingpyx 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpyxHost` class，`core/host/readingpyx/ReadingpyxHost.kt:17`，文件 246 行 —— 阅读圣饼匣柜状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，匣格数与锁舌数 钳制、启闭庄重折算与卡涩判定收口在本类，接线侧只
- `PyxSpec` data class，`core/host/readingpyx/ReadingpyxModel.kt:14`，文件 73 行 —— 圣饼匣柜规格（不可变，外部只读）。 @property compartmentCount 匣格数，钳到 [1, 12]（判据①）。 @pro
- `PyxState` data class，`core/host/readingpyx/ReadingpyxModel.kt:26`，文件 73 行 —— 圣饼匣柜状态快照（不可变，外部只读）。 @property spec 当前匣柜规格；未设匣格时格数取下限、锁舌取下限（判据⑥ Empty）。
- `ReadingpyxEvent` sealed interface，`core/host/readingpyx/ReadingpyxModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，匣柜规则收口在 [ReadingpyxHost]。 *
- `ReadingpyxMark` enum class，`core/host/readingpyx/ReadingpyxModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  卡涩  同参幂等  拒入  非法输入进 Failed。 *
- `ReadingpyxStage` enum class，`core/host/readingpyx/ReadingpyxModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sticking） Empty（未设匣格） Failed。 *
- `ReadingpyxStats` data class，`core/host/readingpyx/ReadingpyxStats.kt:12`，文件 36 行 —— 圣饼匣柜统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
