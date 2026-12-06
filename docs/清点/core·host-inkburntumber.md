# core / host/inkburntumber 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkburntumberHost` class，`core/host/inkburntumber/InkburntumberHost.kt:18`，文件 257 行 —— 焦赭墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，煅温钳制、 暖褐深度折算与发黑判定收口在本类，接线侧只能发事件不能就地
- `BurntumberSpec` data class，`core/host/inkburntumber/InkburntumberModel.kt:14`，文件 73 行 —— 焦赭墨规格（不可变，外部只读）。 @property calcineTempC 煅烧温（℃），钳到 [120, 600]（判据①）。 @pr
- `BurntumberState` data class，`core/host/inkburntumber/InkburntumberModel.kt:26`，文件 73 行 —— 焦赭墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设煅温时恒温 0、铁氧 0（判据⑥ Empty 口径）。 @
- `InkburntumberEvent` sealed interface，`core/host/inkburntumber/InkburntumberModel.kt:33`，文件 73 行 —— 事件封闭集合：焦赭墨发动作，煅烧规则收口在 [InkburntumberHost]。 *
- `InkburntumberMark` enum class，`core/host/inkburntumber/InkburntumberModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发黑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkburntumberStage` enum class，`core/host/inkburntumber/InkburntumberModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  blackened） Empty（未设煅温） Failed。 *
- `InkburntumberStats` data class，`core/host/inkburntumber/InkburntumberStats.kt:12`，文件 36 行 —— 焦赭墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
