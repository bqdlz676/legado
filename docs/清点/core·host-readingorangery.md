# core / host/readingorangery 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingorangeryHost` class，`core/host/readingorangery/ReadingorangeryHost.kt:23`，文件 249 行 —— 橙园温室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格数  湿度钳制、 冬日阅读光折算与返潮判定收口在本类，接线侧只能发
- `OrangerySpec` data class，`core/host/readingorangery/ReadingorangeryModel.kt:14`，文件 73 行 —— 橙园温室规格（不可变，外部只读）。 @property glassPaneCount 玻璃格数，钳到 [4, 40]（判据①）。 @prop
- `OrangeryState` data class，`core/host/readingorangery/ReadingorangeryModel.kt:26`，文件 73 行 —— 橙园温室状态快照（不可变，外部只读）。 @property spec 当前温室规格；未设玻璃时格数恒 4、湿度恒 0（判据⑥ Empty 口
- `ReadingorangeryEvent` sealed interface，`core/host/readingorangery/ReadingorangeryModel.kt:33`，文件 73 行 —— 事件封闭集合：温室发动作，格数  湿度规则收口在 [ReadingorangeryHost]。 *
- `ReadingorangeryMark` enum class，`core/host/readingorangery/ReadingorangeryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  返潮  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingorangeryStage` enum class，`core/host/readingorangery/ReadingorangeryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  damp） Empty（未设玻璃） Failed。 *
- `ReadingorangeryStats` data class，`core/host/readingorangery/ReadingorangeryStats.kt:12`，文件 36 行 —— 橙园温室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
