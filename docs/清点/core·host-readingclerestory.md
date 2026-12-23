# core / host/readingclerestory 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingclerestoryHost` class，`core/host/readingclerestory/ReadingclerestoryHost.kt:23`，文件 251 行 —— 阅读高侧窗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，窗带高  长钳制、 顶部采光折算与眩目判定收口在本类，接线侧只能发
- `ClerestorySpec` data class，`core/host/readingclerestory/ReadingclerestoryModel.kt:14`，文件 73 行 —— 高侧窗规格（不可变，外部只读）。 @property bandHeightDp 窗带高（dp），钳到 [100, 800]，越界计 clam
- `ClerestoryState` data class，`core/host/readingclerestory/ReadingclerestoryModel.kt:26`，文件 73 行 —— 高侧窗状态快照（不可变，外部只读）。 @property spec 当前窗带规格；未设窗带高时高恒 0、长恒 400（判据⑥ Empty 口
- `ReadingclerestoryEvent` sealed interface，`core/host/readingclerestory/ReadingclerestoryModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，窗带高  长钳制与眩目判定规则收口在 [ReadingclerestoryHost]。 *
- `ReadingclerestoryMark` enum class，`core/host/readingclerestory/ReadingclerestoryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  眩目  重复幂等  空态或 Failed 拒入  非有限输入进 Failed。 *
- `ReadingclerestoryStage` enum class，`core/host/readingclerestory/ReadingclerestoryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  glaring） Empty（未设窗带高） Failed。 *
- `ReadingclerestoryStats` data class，`core/host/readingclerestory/ReadingclerestoryStats.kt:12`，文件 36 行 —— 阅读高侧窗统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
