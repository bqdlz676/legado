# core / host/readingtaberna 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingtabernaHost` class，`core/host/readingtaberna/ReadingtabernaHost.kt:20`，文件 251 行 —— 阅读酒馆状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜台位钳制、 热闹折算与嘈杂判定收口在本类，接线侧只能发事件不能就地
- `TabernaSpec` data class，`core/host/readingtaberna/ReadingtabernaModel.kt:14`，文件 73 行 —— 酒馆规格（不可变，外部只读）。 @property counterSeats 柜台位，钳到 [1, 12]（判据①）。 @property 
- `TabernaState` data class，`core/host/readingtaberna/ReadingtabernaModel.kt:26`，文件 73 行 —— 酒馆状态快照（不可变，外部只读）。 @property spec 当前酒馆规格；未设柜台位时柜台位恒 0、酒坛数 0（判据⑥ Empty 口
- `ReadingtabernaEvent` sealed interface，`core/host/readingtaberna/ReadingtabernaModel.kt:33`，文件 73 行 —— 事件封闭集合：酒馆发动作，热闹与嘈杂规则收口在 [ReadingtabernaHost]。 *
- `ReadingtabernaMark` enum class，`core/host/readingtaberna/ReadingtabernaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  嘈杂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingtabernaStage` enum class，`core/host/readingtaberna/ReadingtabernaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  noisy） Empty（未设柜台位） Failed。 *
- `ReadingtabernaStats` data class，`core/host/readingtaberna/ReadingtabernaStats.kt:12`，文件 36 行 —— 阅读酒馆统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
