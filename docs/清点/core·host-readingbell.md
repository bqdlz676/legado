# core / host/readingbell 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingbellHost` class，`core/host/readingbell/ReadingbellHost.kt:22`，文件 211 行 —— 阅读铃状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间隔钳制、敲铃与 回绕规则收口在本类，接线侧只能发事件不能就地改状态；
- `BellSpec` data class，`core/host/readingbell/ReadingbellModel.kt:14`，文件 76 行 —— 单铃规格（不可变，外部只读）。 @property intervalMin 提醒间隔分钟，钳到 [5, 120]，越界计 clamped（判
- `BellState` data class，`core/host/readingbell/ReadingbellModel.kt:26`，文件 76 行 —— 阅读铃状态快照（不可变，外部只读）。 @property spec 当前铃规格。 @property rings 累计成功敲铃次数（判据③）
- `ReadingbellEvent` sealed interface，`core/host/readingbell/ReadingbellModel.kt:33`，文件 76 行 —— 事件封闭集合：阅读侧发动作，间隔钳制、敲铃与回绕规则收口在 [ReadingbellHost]。 *
- `ReadingbellMark` enum class，`core/host/readingbell/ReadingbellModel.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  间隔钳制  拒入  跨日回绕  间隔重映射  重复幂等。 *
- `ReadingbellStage` enum class，`core/host/readingbell/ReadingbellModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  wrapped  remapped） Empty（未设间隔） Failed。
- `ReadingbellStats` data class，`core/host/readingbell/ReadingbellStats.kt:11`，文件 37 行 —— 阅读铃统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
