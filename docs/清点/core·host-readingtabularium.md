# core / host/readingtabularium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingtabulariumHost` class，`core/host/readingtabularium/ReadingtabulariumHost.kt:17`，文件 256 行 —— 阅读档案库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜列钳制、 查档速率折算与积压判定收口在本类，接线侧只能发事件不能
- `TabulariumSpec` data class，`core/host/readingtabularium/ReadingtabulariumModel.kt:14`，文件 73 行 —— 档案库规格（不可变，外部只读）。 @property cabinetColumnCount 柜列数，钳到 [2, 40]（判据①）。 @pr
- `TabulariumState` data class，`core/host/readingtabularium/ReadingtabulariumModel.kt:26`，文件 73 行 —— 档案库状态快照（不可变，外部只读）。 @property spec 当前档案库规格；未设柜列时柜列恒 0、检索牌 0（判据⑥ Empty 口
- `ReadingtabulariumEvent` sealed interface，`core/host/readingtabularium/ReadingtabulariumModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读档案库发动作，查档速率规则收口在 [ReadingtabulariumHost]。 *
- `ReadingtabulariumMark` enum class，`core/host/readingtabularium/ReadingtabulariumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  积压  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingtabulariumStage` enum class，`core/host/readingtabularium/ReadingtabulariumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  backlogged） Empty（未设柜列） Failed。 *
- `ReadingtabulariumStats` data class，`core/host/readingtabularium/ReadingtabulariumStats.kt:12`，文件 36 行 —— 阅读档案库统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
