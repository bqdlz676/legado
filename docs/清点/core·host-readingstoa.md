# core / host/readingstoa 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingstoaHost` class，`core/host/readingstoa/ReadingstoaHost.kt:23`，文件 254 行 —— 阅读柱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，开间  檐高钳制、 遮阳游走折算与闷热判定收口在本类，接线侧只能发事
- `StoaSpec` data class，`core/host/readingstoa/ReadingstoaModel.kt:14`，文件 73 行 —— 阅读柱廊规格（不可变，外部只读）。 @property bayCount 开间数，钳到 [3, 40]（判据①）。 @property ea
- `StoaState` data class，`core/host/readingstoa/ReadingstoaModel.kt:26`，文件 73 行 —— 阅读柱廊状态快照（不可变，外部只读）。 @property spec 当前柱廊规格；未设开间时开间恒下限 3、檐高恒下限 2000（判据⑥ 
- `ReadingstoaEvent` sealed interface，`core/host/readingstoa/ReadingstoaModel.kt:33`，文件 73 行 —— 事件封闭集合：柱廊发动作，开间  檐高规则收口在 [ReadingstoaHost]。 *
- `ReadingstoaMark` enum class，`core/host/readingstoa/ReadingstoaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  闷热  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingstoaStage` enum class，`core/host/readingstoa/ReadingstoaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stuffy） Empty（未设开间） Failed。 *
- `ReadingstoaStats` data class，`core/host/readingstoa/ReadingstoaStats.kt:12`，文件 36 行 —— 阅读柱廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
