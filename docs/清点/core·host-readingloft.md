# core / host/readingloft 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingloftHost` class，`core/host/readingloft/ReadingloftHost.kt:23`，文件 258 行 —— 阅读阁楼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，净高  斜顶角钳制、 余量折算与碰头判定收口在本类，接线侧只能发事件
- `LoftSpec` data class，`core/host/readingloft/ReadingloftModel.kt:14`，文件 73 行 —— 阁楼规格（不可变，外部只读）。 @property clearHeightMm 阁楼净高（mm），钳到 [1200, 2600]（判据①）。
- `LoftState` data class，`core/host/readingloft/ReadingloftModel.kt:26`，文件 73 行 —— 阁楼状态快照（不可变，外部只读）。 @property spec 当前阁楼规格；未设净高时净高恒 0、斜顶角恒 0（判据⑥ Empty 口径
- `ReadingloftEvent` sealed interface，`core/host/readingloft/ReadingloftModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读阁楼发动作，净高  斜顶角规则收口在 [ReadingloftHost]。 *
- `ReadingloftMark` enum class，`core/host/readingloft/ReadingloftModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  碰头  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingloftStage` enum class，`core/host/readingloft/ReadingloftModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  knocksHead） Empty（未设净高） Failed。 *
- `ReadingloftStats` data class，`core/host/readingloft/ReadingloftStats.kt:12`，文件 36 行 —— 阅读阁楼统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
