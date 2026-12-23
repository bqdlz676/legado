# core / host/readingpergola 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpergolaHost` class，`core/host/readingpergola/ReadingpergolaHost.kt:22`，文件 226 行 —— 庭院阅读藤架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架高  藤蔓钳制 与过暗判定收口在本类，接线侧只能发事件不能就地
- `PergolaSpec` data class，`core/host/readingpergola/ReadingpergolaModel.kt:15`，文件 71 行 —— 藤架规格（不可变，外部只读）。 @property pergolaHeightDp 架高（dp），钳到 [220, 500]，越界计 cla
- `PergolaState` data class，`core/host/readingpergola/ReadingpergolaModel.kt:27`，文件 71 行 —— 藤架状态快照（不可变，外部只读）。 @property spec 当前藤架规格。 @property shade 遮阴度 = min(1, 
- `ReadingpergolaEvent` sealed interface，`core/host/readingpergola/ReadingpergolaModel.kt:34`，文件 71 行 —— 事件封闭集合：排版侧发动作，架高  藤蔓钳制与过暗判定规则收口在 [ReadingpergolaHost]。 *
- `ReadingpergolaMark` enum class，`core/host/readingpergola/ReadingpergolaModel.kt:47`，文件 71 行 —— 本包内收口标记：常规接受  层级钳制  藤架过暗  空态或 Failed 拒入  重复幂等。 *
- `ReadingpergolaStage` enum class，`core/host/readingpergola/ReadingpergolaModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  tooDark） Empty（未设架高） Failed。 *
- `ReadingpergolaStats` data class，`core/host/readingpergola/ReadingpergolaStats.kt:11`，文件 35 行 —— 阅读藤架统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
