# core / host/readingfauces 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingfaucesHost` class，`core/host/readingfauces/ReadingfaucesHost.kt:26`，文件 266 行 —— 门厅过道状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深  侧龛数钳制、 过渡指数折算与拥堵判定收口在本类，接线侧只能发
- `FaucesSpec` data class，`core/host/readingfauces/ReadingfaucesModel.kt:14`，文件 73 行 —— 门厅过道规格（不可变，外部只读）。 @property passageDepthMm 门廊进深（毫米），钳到 [600, 6000]（判据①
- `FaucesState` data class，`core/host/readingfauces/ReadingfaucesModel.kt:26`，文件 73 行 —— 门厅过道状态快照（不可变，外部只读）。 @property spec 当前过道规格；未设进深时进深恒 600、侧龛恒 0（判据⑥ Empty
- `ReadingfaucesEvent` sealed interface，`core/host/readingfauces/ReadingfaucesModel.kt:33`，文件 73 行 —— 事件封闭集合：过道发动作，进深  侧龛规则收口在 [ReadingfaucesHost]。 *
- `ReadingfaucesMark` enum class，`core/host/readingfauces/ReadingfaucesModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拥堵  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingfaucesStage` enum class，`core/host/readingfauces/ReadingfaucesModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  congested） Empty（未设进深） Failed。 *
- `ReadingfaucesStats` data class，`core/host/readingfauces/ReadingfaucesStats.kt:12`，文件 36 行 —— 门厅过道统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
