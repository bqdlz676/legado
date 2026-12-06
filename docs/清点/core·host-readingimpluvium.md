# core / host/readingimpluvium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingimpluviumHost` class，`core/host/readingimpluvium/ReadingimpluviumHost.kt:23`，文件 258 行 —— 阅读天井蓄水池状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，池面积  挑出钳制、 反射度折算与溢水判定收口在本类，接线侧只
- `ImpluviumSpec` data class，`core/host/readingimpluvium/ReadingimpluviumModel.kt:14`，文件 73 行 —— 天井蓄水池规格（不可变，外部只读）。 @property poolAreaM2 池面积（平方米），钳到 [1, 30]（判据①）。 @pro
- `ImpluviumState` data class，`core/host/readingimpluvium/ReadingimpluviumModel.kt:26`，文件 73 行 —— 天井蓄水池状态快照（不可变，外部只读）。 @property spec 当前蓄水池规格；未设池面积时面积恒下限、挑出恒下限（判据⑥ Empt
- `ReadingimpluviumEvent` sealed interface，`core/host/readingimpluvium/ReadingimpluviumModel.kt:33`，文件 73 行 —— 事件封闭集合：蓄水池发动作，池面积  挑出规则收口在 [ReadingimpluviumHost]。 *
- `ReadingimpluviumMark` enum class，`core/host/readingimpluvium/ReadingimpluviumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  溢水  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingimpluviumStage` enum class，`core/host/readingimpluvium/ReadingimpluviumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overflowing） Empty（未设池面积） Failed。 *
- `ReadingimpluviumStats` data class，`core/host/readingimpluvium/ReadingimpluviumStats.kt:12`，文件 36 行 —— 阅读天井蓄水池统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snap
