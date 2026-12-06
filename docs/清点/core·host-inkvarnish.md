# core / host/inkvarnish 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkvarnishHost` class，`core/host/inkvarnish/InkvarnishHost.kt:23`，文件 205 行 —— 墨漆层状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数  磨损钳制与露底 规则收口在本类，接线侧只能发事件不能就地改状态
- `VarnishSpec` data class，`core/host/inkvarnish/InkvarnishModel.kt:14`，文件 61 行 —— 墨漆规格（不可变，外部只读）。 @property layers 漆层数；钳到 [1, 7]，越界计 clamped（判据①）；未设漆层落 
- `VarnishState` data class，`core/host/inkvarnish/InkvarnishModel.kt:26`，文件 61 行 —— 墨漆状态快照（不可变，外部只读）。 @property spec 当前墨漆规格；未设漆层时为 Empty（判据⑥）。 @property g
- `InkvarnishEvent` sealed interface，`core/host/inkvarnish/InkvarnishModel.kt:33`，文件 61 行 —— 事件封闭集合：墨漆发动作，层数  磨损钳制与露底判定规则收口在 [InkvarnishHost]。 *
- `InkvarnishMark` enum class，`core/host/inkvarnish/InkvarnishModel.kt:46`，文件 61 行 —— 本包内收口标记：常规接受  钳制  磨穿露底  同值幂等  拒入。 *
- `InkvarnishStage` enum class，`core/host/inkvarnish/InkvarnishModel.kt:55`，文件 61 行 —— 宿主四态：Ready  Degraded（有 clamped  exposed） Empty（未设漆层） Failed。 *
- `InkvarnishStats` data class，`core/host/inkvarnish/InkvarnishStats.kt:12`，文件 36 行 —— 墨漆层统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
