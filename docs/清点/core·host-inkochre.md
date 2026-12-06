# core / host/inkochre 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkochreHost` class，`core/host/inkochre/InkochreHost.kt:17`，文件 246 行 —— 赭石墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，含铁钳制、 暖调强度折算与发灰判定收口在本类，接线侧只能发事件不能就地
- `OchreSpec` data class，`core/host/inkochre/InkochreModel.kt:14`，文件 73 行 —— 赭石墨规格（不可变，外部只读）。 @property ironRatio 含铁量比，钳到 [0, 1]（判据①）。 @property ca
- `OchreState` data class，`core/host/inkochre/InkochreModel.kt:26`，文件 73 行 —— 赭石墨状态快照（不可变，外部只读）。 @property spec 当前赭石墨规格；未设含铁时含铁恒 0、温度 0（判据⑥ Empty 口径
- `InkochreEvent` sealed interface，`core/host/inkochre/InkochreModel.kt:33`，文件 73 行 —— 事件封闭集合：赭石墨发动作，暖调规则收口在 [InkochreHost]。 *
- `InkochreMark` enum class，`core/host/inkochre/InkochreModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发灰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkochreStage` enum class，`core/host/inkochre/InkochreModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dulled） Empty（未设含铁） Failed。 *
- `InkochreStats` data class，`core/host/inkochre/InkochreStats.kt:12`，文件 36 行 —— 赭石墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
