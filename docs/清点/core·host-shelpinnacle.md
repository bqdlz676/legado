# core / host/shelpinnacle 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelpinnacleHost` class，`core/host/shelpinnacle/ShelpinnacleHost.kt:17`，文件 241 行 —— 书架尖塔顶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，塔级与收分率 钳制、塔势高耸折算与失衡判定收口在本类，接线侧只能发
- `PinnacleSpec` data class，`core/host/shelpinnacle/ShelpinnacleModel.kt:14`，文件 73 行 —— 尖塔顶规格（不可变，外部只读）。 @property tierCount 塔级数，钳到 [1, 8]，越界计 clamped（判据①）。 @
- `PinnacleState` data class，`core/host/shelpinnacle/ShelpinnacleModel.kt:26`，文件 73 行 —— 尖塔顶状态快照（不可变，外部只读）。 @property spec 当前塔级数与收分率；未设塔级时塔级取下限、收分率取下限（判据⑥ Empt
- `ShelpinnacleEvent` sealed interface，`core/host/shelpinnacle/ShelpinnacleModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，尖塔顶规则收口在 [ShelpinnacleHost]。 *
- `ShelpinnacleMark` enum class，`core/host/shelpinnacle/ShelpinnacleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  失衡  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelpinnacleStage` enum class，`core/host/shelpinnacle/ShelpinnacleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  unstable） Empty（未设塔级） Failed。 *
- `ShelpinnacleStats` data class，`core/host/shelpinnacle/ShelpinnacleStats.kt:12`，文件 36 行 —— 尖塔顶统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
