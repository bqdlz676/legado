# core / host/inkbitumen 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkbitumenHost` class，`core/host/inkbitumen/InkbitumenHost.kt:23`，文件 253 行 —— 沥青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，沥青量  稀释比钳制、 黝黑覆盖折算与滞涩判定收口在本类，接线侧只能发
- `BitumenSpec` data class，`core/host/inkbitumen/InkbitumenModel.kt:14`，文件 73 行 —— 沥青墨规格（不可变，外部只读）。 @property bitumenG 沥青量（克），钳到 [0, 90]（判据①）。 @property 
- `BitumenState` data class，`core/host/inkbitumen/InkbitumenModel.kt:26`，文件 73 行 —— 沥青墨状态快照（不可变，外部只读）。 @property spec 当前沥青墨规格；未设沥青时沥青量恒 0、稀释比恒 0（判据⑥ Empty
- `InkbitumenEvent` sealed interface，`core/host/inkbitumen/InkbitumenModel.kt:33`，文件 73 行 —— 事件封闭集合：沥青墨发动作，沥青量  稀释比规则收口在 [InkbitumenHost]。 *
- `InkbitumenMark` enum class，`core/host/inkbitumen/InkbitumenModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  滞涩  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkbitumenStage` enum class，`core/host/inkbitumen/InkbitumenModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sluggish） Empty（未设沥青） Failed。 *
- `InkbitumenStats` data class，`core/host/inkbitumen/InkbitumenStats.kt:12`，文件 36 行 —— 沥青墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
