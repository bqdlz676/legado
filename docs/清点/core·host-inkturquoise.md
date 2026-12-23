# core / host/inkturquoise 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkturquoiseHost` class，`core/host/inkturquoise/InkturquoiseHost.kt:24`，文件 262 行 —— 绿松石成色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粒度  铜比钳制、 饱和度折算与失透判定收口在本类，接线侧只能发事
- `TurquoiseSpec` data class，`core/host/inkturquoise/InkturquoiseModel.kt:15`，文件 74 行 —— 绿松石配方规格（不可变，外部只读）。 @property grain 石粉粒度，钳到 [0, 1]（判据①）。 @property copp
- `TurquoiseState` data class，`core/host/inkturquoise/InkturquoiseModel.kt:27`，文件 74 行 —— 绿松石状态快照（不可变，外部只读）。 @property spec 当前配方规格；未设粒度时粒度恒 0、铜盐比例恒 0（判据⑥ Empty 
- `InkturquoiseEvent` sealed interface，`core/host/inkturquoise/InkturquoiseModel.kt:34`，文件 74 行 —— 事件封闭集合：磨料发起动作，松石成色规则收口在 [InkturquoiseHost]。 *
- `InkturquoiseMark` enum class，`core/host/inkturquoise/InkturquoiseModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  失透  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkturquoiseStage` enum class，`core/host/inkturquoise/InkturquoiseModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  dulled） Empty（未设粒度） Failed。 *
- `InkturquoiseStats` data class，`core/host/inkturquoise/InkturquoiseStats.kt:12`，文件 36 行 —— 绿松石成色统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
