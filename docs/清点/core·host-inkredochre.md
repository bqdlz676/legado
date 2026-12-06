# core / host/inkredochre 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkredochreHost` class，`core/host/inkredochre/InkredochreHost.kt:23`，文件 255 行 —— 红赭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，含铁量  细度钳制、 饱和折算与发暗判定收口在本类，接线侧只能发事件不能
- `RedochreSpec` data class，`core/host/inkredochre/InkredochreModel.kt:14`，文件 73 行 —— 红赭规格（不可变，外部只读）。 @property ironContent 含铁量，钳到 [0, 1]（判据①）。 @property fi
- `RedochreState` data class，`core/host/inkredochre/InkredochreModel.kt:26`，文件 73 行 —— 红赭状态快照（不可变，外部只读）。 @property spec 当前红赭规格；未设含铁时含铁恒 0、细度恒 0（判据⑥ Empty 口径）
- `InkredochreEvent` sealed interface，`core/host/inkredochre/InkredochreModel.kt:33`，文件 73 行 —— 事件封闭集合：红赭发动作，饱和规则收口在 [InkredochreHost]。 *
- `InkredochreMark` enum class，`core/host/inkredochre/InkredochreModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkredochreStage` enum class，`core/host/inkredochre/InkredochreModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  darkened） Empty（未设含铁） Failed。 *
- `InkredochreStats` data class，`core/host/inkredochre/InkredochreStats.kt:12`，文件 36 行 —— 红赭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
