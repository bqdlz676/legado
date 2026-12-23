# core / host/shelffascia 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelffasciaHost` class，`core/host/shelffascia/ShelffasciaHost.kt:23`，文件 259 行 —— 束带线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带高  出挑钳制、 拉伸感折算与收头断裂判定收口在本类，接线侧只能发
- `FasciaSpec` data class，`core/host/shelffascia/ShelffasciaModel.kt:14`，文件 73 行 —— 束带线脚规格（不可变，外部只读）。 @property bandHeightMm 带高（毫米），钳到 [6, 120]（判据①）。 @pro
- `FasciaState` data class，`core/host/shelffascia/ShelffasciaModel.kt:26`，文件 73 行 —— 束带线脚状态快照（不可变，外部只读）。 @property spec 当前线脚规格；未设带高时带高恒 6mm、出挑恒 2mm（判据⑥ Emp
- `ShelffasciaEvent` sealed interface，`core/host/shelffascia/ShelffasciaModel.kt:33`，文件 73 行 —— 事件封闭集合：束带线脚侧发动作，带高  出挑规则收口在 [ShelffasciaHost]。 *
- `ShelffasciaMark` enum class，`core/host/shelffascia/ShelffasciaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  收头断裂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelffasciaStage` enum class，`core/host/shelffascia/ShelffasciaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cutShort） Empty（未设带高） Failed。 *
- `ShelffasciaStats` data class，`core/host/shelffascia/ShelffasciaStats.kt:12`，文件 36 行 —— 束带线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
