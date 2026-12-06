# core / host/inktannin 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InktanninHost` class，`core/host/inktannin/InktanninHost.kt:17`，文件 249 行 —— 单宁墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，单宁钳制、 沉褐折算与泛绿判定收口在本类，接线侧只能发事件不能就地改状
- `TanninSpec` data class，`core/host/inktannin/InktanninModel.kt:14`，文件 73 行 —— 单宁墨规格（不可变，外部只读）。 @property tanninG 单宁量（g），钳到 [0, 90]（判据①）。 @property i
- `TanninState` data class，`core/host/inktannin/InktanninModel.kt:26`，文件 73 行 —— 单宁墨状态快照（不可变，外部只读）。 @property spec 当前单宁墨规格；未设单宁量时单宁恒 0f、铁媒比恒 0f（判据⑥ Emp
- `InktanninEvent` sealed interface，`core/host/inktannin/InktanninModel.kt:33`，文件 73 行 —— 事件封闭集合：单宁墨发动作，沉褐折算与泛绿判定收口在 [InktanninHost]。 *
- `InktanninMark` enum class，`core/host/inktannin/InktanninModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  泛绿  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InktanninStage` enum class，`core/host/inktannin/InktanninModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  greenish） Empty（未设单宁） Failed。 *
- `InktanninStats` data class，`core/host/inktannin/InktanninStats.kt:12`，文件 36 行 —— 单宁墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
