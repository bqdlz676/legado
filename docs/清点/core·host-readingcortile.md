# core / host/readingcortile 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcortileHost` class，`core/host/readingcortile/ReadingcortileHost.kt:23`，文件 258 行 —— 阅读内院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，露天比  回廊深钳制、 适宜度折算与阴湿判定收口在本类，接线侧只能发
- `CortileSpec` data class，`core/host/readingcortile/ReadingcortileModel.kt:14`，文件 73 行 —— 内院规格（不可变，外部只读）。 @property openSkyRatio 院心露天比，钳到 [0, 1]（判据①）。 @property
- `CortileState` data class，`core/host/readingcortile/ReadingcortileModel.kt:26`，文件 73 行 —— 内院状态快照（不可变，外部只读）。 @property spec 当前内院规格；未设露天比时露天比恒 0、回廊深恒 200（判据⑥ Empt
- `ReadingcortileEvent` sealed interface，`core/host/readingcortile/ReadingcortileModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读内院发动作，露天比  回廊深规则收口在 [ReadingcortileHost]。 *
- `ReadingcortileMark` enum class，`core/host/readingcortile/ReadingcortileModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  阴湿  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcortileStage` enum class，`core/host/readingcortile/ReadingcortileModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  damp） Empty（未设露天比） Failed。 *
- `ReadingcortileStats` data class，`core/host/readingcortile/ReadingcortileStats.kt:12`，文件 36 行 —— 阅读内院统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
