# core / host/inkmaygreen 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkmaygreenHost` class，`core/host/inkmaygreen/InkmaygreenHost.kt:23`，文件 245 行 —— 五月绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，两比例钳制、 青翠度折算与泛白判定收口在本类，接线侧只能发事件不能就
- `MaygreenSpec` data class，`core/host/inkmaygreen/InkmaygreenModel.kt:14`，文件 73 行 —— 五月绿墨规格（不可变，外部只读）。 @property buckthornRatio 键树皮汁比例，钳到 [0, 1]（判据①）。 @pro
- `MaygreenState` data class，`core/host/inkmaygreen/InkmaygreenModel.kt:26`，文件 73 行 —— 五月绿墨状态快照（不可变，外部只读）。 @property spec 当前墨色规格；未设键树汁时两比例恒 0（判据⑥ Empty 口径）。 
- `InkmaygreenEvent` sealed interface，`core/host/inkmaygreen/InkmaygreenModel.kt:33`，文件 73 行 —— 事件封闭集合：五月绿墨发动作，配色规则收口在 [InkmaygreenHost]。 *
- `InkmaygreenMark` enum class，`core/host/inkmaygreen/InkmaygreenModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  泛白  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkmaygreenStage` enum class，`core/host/inkmaygreen/InkmaygreenModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  chalky） Empty（未设键树汁） Failed。 *
- `InkmaygreenStats` data class，`core/host/inkmaygreen/InkmaygreenStats.kt:12`，文件 36 行 —— 五月绿墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
