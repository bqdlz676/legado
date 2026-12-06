# core / host/readingledge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingledgeHost` class，`core/host/readingledge/ReadingledgeHost.kt:23`，文件 231 行 —— 阅读窗台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，滑落风险与挡条 规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `LedgeSpec` data class，`core/host/readingledge/ReadingledgeModel.kt:14`，文件 73 行 ⚠同名2处 —— 搁书位规格（不可变，外部只读）。 @property depthMm 窗台台深 mm，钳到 [80, 400]（判据①）。 @propert
- `LedgeState` data class，`core/host/readingledge/ReadingledgeModel.kt:26`，文件 73 行 ⚠同名2处 —— 搁书位状态快照（不可变，外部只读）。 @property spec 当前搁书位规格；无台深信息时台深取下限、书高取下限（判据⑥ Empty）
- `ReadingledgeEvent` sealed interface，`core/host/readingledge/ReadingledgeModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，窗台规则收口在 [ReadingledgeHost]。 *
- `ReadingledgeMark` enum class，`core/host/readingledge/ReadingledgeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需挡条  同参幂等  拒入  非有限输入进 Failed。 *
- `ReadingledgeStage` enum class，`core/host/readingledge/ReadingledgeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needsRail） Empty（未设台深） Failed。 *
- `ReadingledgeStats` data class，`core/host/readingledge/ReadingledgeStats.kt:12`，文件 36 行 —— 阅读窗台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
