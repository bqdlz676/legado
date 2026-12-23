# core / host/readingtransom 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingtransomHost` class，`core/host/readingtransom/ReadingtransomHost.kt:23`，文件 246 行 —— 阅读气窗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，窗高  风力钳制、 通风量折算与吹动判定收口在本类，接线侧只能发事件
- `TransomSpec` data class，`core/host/readingtransom/ReadingtransomModel.kt:14`，文件 73 行 —— 气窗规格（不可变，外部只读）。 @property ventHeightDp 窗高 dp，钳到 [80, 320]，越界计 clamped（
- `TransomState` data class，`core/host/readingtransom/ReadingtransomModel.kt:26`，文件 73 行 —— 气窗状态快照（不可变，外部只读）。 @property spec 当前气窗规格；未设窗高时窗高 0、风力 0（判据⑥ Empty 口径）。 
- `ReadingtransomEvent` sealed interface，`core/host/readingtransom/ReadingtransomModel.kt:33`，文件 73 行 —— 事件封闭集合：读书位侧发动作，通风量与吹动规则收口在 [ReadingtransomHost]。 *
- `ReadingtransomMark` enum class，`core/host/readingtransom/ReadingtransomModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  吹动书页  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingtransomStage` enum class，`core/host/readingtransom/ReadingtransomModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  pageFlutter） Empty（未设窗高） Failed。 *
- `ReadingtransomStats` data class，`core/host/readingtransom/ReadingtransomStats.kt:12`，文件 36 行 —— 阅读气窗统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
