# core / host/readingcarrel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingcarrelHost` class，`core/host/readingcarrel/ReadingcarrelHost.kt:23`，文件 258 行 —— 阅书龛状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛位  板率钳制、 专注折算与互扰判定收口在本类，接线侧只能发事件不能
- `CarrelSpec` data class，`core/host/readingcarrel/ReadingcarrelModel.kt:14`，文件 73 行 ⚠同名2处 —— 阅书龛规格（不可变，外部只读）。 @property niches 龛位数，钳到 [1, 60]（判据①）。 @property scree
- `CarrelState` data class，`core/host/readingcarrel/ReadingcarrelModel.kt:26`，文件 73 行 ⚠同名2处 —— 阅书龛状态快照（不可变，外部只读）。 @property spec 当前阅书龛规格；未设龛位时龛位恒 1、隔光板率恒 0（判据⑥ Empty
- `ReadingcarrelEvent` sealed interface，`core/host/readingcarrel/ReadingcarrelModel.kt:33`，文件 73 行 —— 事件封闭集合：阅书龛发动作，专注规则收口在 [ReadingcarrelHost]。 *
- `ReadingcarrelMark` enum class，`core/host/readingcarrel/ReadingcarrelModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  互扰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcarrelStage` enum class，`core/host/readingcarrel/ReadingcarrelModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  disturbed） Empty（未设龛位） Failed。 *
- `ReadingcarrelStats` data class，`core/host/readingcarrel/ReadingcarrelStats.kt:12`，文件 36 行 —— 阅书龛统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
