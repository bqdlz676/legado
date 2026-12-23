# core / host/readinglavabo 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinglavaboHost` class，`core/host/readinglavabo/ReadinglavaboHost.kt:23`，文件 258 行 —— 洗手所状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，盆位  流速钳制、 便利折算与积水判定收口在本类，接线侧只能发事件不能
- `LavaboSpec` data class，`core/host/readinglavabo/ReadinglavaboModel.kt:14`，文件 73 行 —— 洗手所规格（不可变，外部只读）。 @property basins 盆位数，钳到 [1, 12]（判据①）。 @property flowR
- `LavaboState` data class，`core/host/readinglavabo/ReadinglavaboModel.kt:26`，文件 73 行 —— 洗手所状态快照（不可变，外部只读）。 @property spec 当前洗手所规格；未设盆位时盆位恒 1、流速恒 0（判据⑥ Empty 口
- `ReadinglavaboEvent` sealed interface，`core/host/readinglavabo/ReadinglavaboModel.kt:33`，文件 73 行 —— 事件封闭集合：洗手所发动作，便利规则收口在 [ReadinglavaboHost]。 *
- `ReadinglavaboMark` enum class，`core/host/readinglavabo/ReadinglavaboModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  积水  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadinglavaboStage` enum class，`core/host/readinglavabo/ReadinglavaboModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  pooling） Empty（未设盆位） Failed。 *
- `ReadinglavaboStats` data class，`core/host/readinglavabo/ReadinglavaboStats.kt:12`，文件 36 行 —— 洗手所统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
