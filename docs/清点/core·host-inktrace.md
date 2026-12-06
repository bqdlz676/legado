# core / host/inktrace 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InktraceHost` class，`core/host/inktrace/InktraceHost.kt:22`，文件 254 行 —— 墨痕状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，痕长  墨淡钳制、 余韵折算与断续判定收口在本类，接线侧只能发事件不能就
- `TraceSpec` data class，`core/host/inktrace/InktraceModel.kt:14`，文件 73 行 —— 墨痕规格（不可变，外部只读）。 @property traceLengthMm 痕线长度（mm），钳到 [5, 200]（判据①）。 @pr
- `TraceState` data class，`core/host/inktrace/InktraceModel.kt:26`，文件 73 行 —— 墨痕状态快照（不可变，外部只读）。 @property spec 当前墨痕规格；未设痕长时痕长恒 0、墨淡 0（判据⑥ Empty 口径）。
- `InktraceEvent` sealed interface，`core/host/inktrace/InktraceModel.kt:33`，文件 73 行 —— 事件封闭集合：墨痕发动作，痕长  墨淡规则收口在 [InktraceHost]。 *
- `InktraceMark` enum class，`core/host/inktrace/InktraceModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断续  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InktraceStage` enum class，`core/host/inktrace/InktraceModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  broken） Empty（未设痕长） Failed。 *
- `InktraceStats` data class，`core/host/inktrace/InktraceStats.kt:12`，文件 36 行 —— 墨痕统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
