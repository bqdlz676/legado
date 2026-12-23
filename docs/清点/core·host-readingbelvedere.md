# core / host/readingbelvedere 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingbelvedereHost` class，`core/host/readingbelvedere/ReadingbelvedereHost.kt:23`，文件 244 行 —— 阅读望楼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，楼高  窗比钳制 与眩晕判定收口在本类，接线侧只能发事件不能就地改状
- `BelvedereSpec` data class，`core/host/readingbelvedere/ReadingbelvedereModel.kt:15`，文件 74 行 —— 望楼规格（不可变，外部只读）。 @property towerHeightDp 楼高 dp，钳到 [600, 2000]，越界计 clamp
- `BelvedereState` data class，`core/host/readingbelvedere/ReadingbelvedereModel.kt:27`，文件 74 行 —— 望楼状态快照（不可变，外部只读）。 @property spec 当前望楼规格；未设楼高时两维取下限（判据⑥ Empty）。 @proper
- `ReadingbelvedereEvent` sealed interface，`core/host/readingbelvedere/ReadingbelvedereModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，楼高  窗比钳制与眩晕判定规则收口在 [ReadingbelvedereHost]。 *
- `ReadingbelvedereMark` enum class，`core/host/readingbelvedere/ReadingbelvedereModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  眩晕  同参幂等  拒入  非有限输入进 Failed。 *
- `ReadingbelvedereStage` enum class，`core/host/readingbelvedere/ReadingbelvedereModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  dizzy） Empty（未设楼高） Failed。 *
- `ReadingbelvedereStats` data class，`core/host/readingbelvedere/ReadingbelvedereStats.kt:11`，文件 35 行 —— 阅读望楼统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
