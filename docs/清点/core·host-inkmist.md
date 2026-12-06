# core / host/inkmist 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkmistHost` class，`core/host/inkmist/InkmistHost.kt:22`，文件 203 行 —— 墨雾状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，密度钳制、层满挤出与 超龄消退收口在本类，接线侧只能发事件不能就地改状态
- `MistLayer` data class，`core/host/inkmist/InkmistModel.kt:14`，文件 71 行 —— 单层墨雾（不可变，外部只读）。 @property bornMs 出生时间戳（由事件入参传入，Host 不取系统时钟）。 @property
- `InkmistState` data class，`core/host/inkmist/InkmistModel.kt:25`，文件 71 行 —— 墨雾状态快照（不可变，外部只读）。 @property layers 当前留存的雾层序列。 @property opacity 各层密度之和
- `InkmistEvent` sealed interface，`core/host/inkmist/InkmistModel.kt:31`，文件 71 行 —— 事件封闭集合：翻页侧发动作，密度钳制  挤出  消退规则收口在 [InkmistHost]。 *
- `InkmistMark` enum class，`core/host/inkmist/InkmistModel.kt:44`，文件 71 行 —— 本包内收口标记：常规接受  越界钳制  挤出最早层  超龄消退  空态拒入  非有限输入进 Failed。 *
- `InkmistStage` enum class，`core/host/inkmist/InkmistModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  displaced  expired） Empty（无雾） Failed。 
- `InkmistStats` data class，`core/host/inkmist/InkmistStats.kt:12`，文件 36 行 —— 墨雾统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
