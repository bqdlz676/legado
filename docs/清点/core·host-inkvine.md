# core / host/inkvine 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkvineHost` class，`core/host/inkvine/InkvineHost.kt:23`，文件 228 行 —— 墨藤状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，生气与枯断 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
- `VineSpec` data class，`core/host/inkvine/InkvineModel.kt:14`，文件 73 行 —— 墨藤规格（不可变，外部只读）。 @property tendrilTurns 藤蔓圈数，钳到 [2, 10]（判据①）。 @property
- `VineState` data class，`core/host/inkvine/InkvineModel.kt:26`，文件 73 行 —— 墨藤状态快照（不可变，外部只读）。 @property spec 当前墨藤规格；未设圈数时圈数取下限、干度取下限（判据⑥ Empty）。 @
- `InkvineEvent` sealed interface，`core/host/inkvine/InkvineModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，墨藤规则收口在 [InkvineHost]。 *
- `VineMark` enum class，`core/host/inkvine/InkvineModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  枯断  同参幂等  拒入  非有限输入进 Failed。 *
- `VineStage` enum class，`core/host/inkvine/InkvineModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  brittle） Empty（未设圈数） Failed。 *
- `InkvineStats` data class，`core/host/inkvine/InkvineStats.kt:12`，文件 36 行 —— 墨藤统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
