# core / host/readingalcove 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingalcoveHost` class，`core/host/readingalcove/ReadingalcoveHost.kt:22`，文件 226 行 —— 阅读壁龛状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛宽  坐具宽钳制与 局促判定收口在本类，接线侧只能发事件不能就地改
- `AlcoveSpec` data class，`core/host/readingalcove/ReadingalcoveModel.kt:14`，文件 70 行 —— 壁龛规格（不可变，外部只读）。 @property nicheWidthDp 龛宽（dp），钳到 [200, 800]，越界计 clampe
- `AlcoveState` data class，`core/host/readingalcove/ReadingalcoveModel.kt:26`，文件 70 行 —— 壁龛状态快照（不可变，外部只读）。 @property spec 当前壁龛规格。 @property slack 余量 = (龛宽 - 坐具
- `ReadingalcoveEvent` sealed interface，`core/host/readingalcove/ReadingalcoveModel.kt:33`，文件 70 行 —— 事件封闭集合：排版侧发动作，龛宽  坐具宽钳制与局促判定规则收口在 [ReadingalcoveHost]。 *
- `ReadingalcoveMark` enum class，`core/host/readingalcove/ReadingalcoveModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  壁龛局促  空态或 Failed 拒入  重复幂等。 *
- `ReadingalcoveStage` enum class，`core/host/readingalcove/ReadingalcoveModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  cramped） Empty（未设龛宽） Failed。 *
- `ReadingalcoveStats` data class，`core/host/readingalcove/ReadingalcoveStats.kt:11`，文件 35 行 —— 阅读壁龛统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
