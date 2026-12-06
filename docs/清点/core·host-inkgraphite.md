# core / host/inkgraphite 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkgraphiteHost` class，`core/host/inkgraphite/InkgraphiteHost.kt:17`，文件 250 行 —— 石墨墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，鳞径与压力 钳制、银灰光泽折算与剥层判定收口在本类，接线侧只能发事件不
- `GraphiteSpec` data class，`core/host/inkgraphite/InkgraphiteModel.kt:14`，文件 73 行 —— 石墨墨规格（不可变，外部只读）。 @property flakeMicron 鳞片径（微米），钳到 [1, 80]（判据①）。 @prope
- `GraphiteState` data class，`core/host/inkgraphite/InkgraphiteModel.kt:26`，文件 73 行 —— 石墨墨状态快照（不可变，外部只读）。 @property spec 当前石墨墨规格；未设鳞径时鳞径取下限、压力取下限（判据⑥ Empty）。
- `InkgraphiteEvent` sealed interface，`core/host/inkgraphite/InkgraphiteModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，石墨墨规则收口在 [InkgraphiteHost]。 *
- `InkgraphiteMark` enum class，`core/host/inkgraphite/InkgraphiteModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  剥层  同参幂等  拒入  非有限输入进 Failed。 *
- `InkgraphiteStage` enum class，`core/host/inkgraphite/InkgraphiteModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  flaked） Empty（未设鳞径） Failed。 *
- `InkgraphiteStats` data class，`core/host/inkgraphite/InkgraphiteStats.kt:12`，文件 36 行 —— 石墨墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
