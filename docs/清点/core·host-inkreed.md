# core / host/inkreed 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkreedHost` class，`core/host/inkreed/InkreedHost.kt:23`，文件 234 行 —— 墨苇状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，苇秆  墨润钳制 与杂乱判定收口在本类，接线侧只能发事件不能就地改状态；
- `ReedSpec` data class，`core/host/inkreed/InkreedModel.kt:15`，文件 74 行 —— 苇丛规格（不可变，外部只读）。 @property stalkCount 苇秆数，钳到 [3, 20]，越界计 clamped（判据①）。 
- `ReedState` data class，`core/host/inkreed/InkreedModel.kt:27`，文件 74 行 —— 苇丛状态快照（不可变，外部只读）。 @property spec 当前苇丛规格；未设苇秆时两维取下限（判据⑥ Empty）。 @proper
- `InkreedEvent` sealed interface，`core/host/inkreed/InkreedModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，苇秆  墨润钳制与杂乱判定规则收口在 [InkreedHost]。 *
- `InkreedMark` enum class，`core/host/inkreed/InkreedModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  杂乱  同参幂等  拒入  非有限输入进 Failed。 *
- `InkreedStage` enum class，`core/host/inkreed/InkreedModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  messy） Empty（未设苇秆） Failed。 *
- `InkreedStats` data class，`core/host/inkreed/InkreedStats.kt:11`，文件 35 行 —— 墨苇统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
