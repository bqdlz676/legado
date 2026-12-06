# core / host/inksapgreen 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InksapgreenHost` class，`core/host/inksapgreen/InksapgreenHost.kt:23`，文件 264 行 —— 树汁绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，树汁  明矾钳制、 绿意折算与褪色判定收口在本类，接线侧只能发事件不
- `SapgreenSpec` data class，`core/host/inksapgreen/InksapgreenModel.kt:14`，文件 73 行 —— 树汁绿墨规格（不可变，外部只读）。 @property juiceRatio 鼠李汁浓度比，钳到 [0, 1]（判据①）。 @propert
- `SapgreenState` data class，`core/host/inksapgreen/InksapgreenModel.kt:26`，文件 73 行 —— 树汁绿墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设树汁时树汁比恒下限 0、明矾比恒下限 0（判据⑥ Emp
- `InksapgreenEvent` sealed interface，`core/host/inksapgreen/InksapgreenModel.kt:33`，文件 73 行 —— 事件封闭集合：树汁绿墨发动作，树汁  明矾规则收口在 [InksapgreenHost]。 *
- `InksapgreenMark` enum class，`core/host/inksapgreen/InksapgreenModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  褪色  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InksapgreenStage` enum class，`core/host/inksapgreen/InksapgreenModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  faded） Empty（未设树汁） Failed。 *
- `InksapgreenStats` data class，`core/host/inksapgreen/InksapgreenStats.kt:12`，文件 36 行 —— 树汁绿墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
