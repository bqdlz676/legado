# core / host/shelfverge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfvergeHost` class，`core/host/shelfverge/ShelfvergeHost.kt:25`，文件 252 行 —— 檐口滴水线状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，分离度  倒流公式与钳制回落规则收口在本类， 接线侧只能发事件
- `VergeSpec` data class，`core/host/shelfverge/ShelfvergeModel.kt:16`，文件 76 行 ⚠同名2处 —— 檐口规格（不可变，外部只读）。 @property overhangMm 出檐量（毫米），钳到 [10, 300]，越界计 clamped（
- `VergeState` data class，`core/host/shelfverge/ShelfvergeModel.kt:28`，文件 76 行 ⚠同名2处 —— 檐口状态快照（不可变，外部只读）。 @property spec 当前出檐量与转角数；未设出檐时为 Empty（判据⑥）。 @propert
- `ShelfvergeEvent` sealed interface，`core/host/shelfverge/ShelfvergeModel.kt:35`，文件 76 行 —— 事件封闭集合：设出檐量  设转角数  复位；钳制、倒流与幂等规则收口在 [ShelfvergeHost]。 *
- `ShelfvergeMark` enum class，`core/host/shelfverge/ShelfvergeModel.kt:48`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  倒流触发  同参幂等  空态拒入  非法输入进 Failed。 *
- `ShelfvergeStage` enum class，`core/host/shelfverge/ShelfvergeModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  backflow） Empty（未设出檐） Failed。 *
- `ShelfvergeStats` data class，`core/host/shelfverge/ShelfvergeStats.kt:14`，文件 40 行 —— 檐口滴水线统计只读快照。 为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；适用条件：后续壳层 接线观测打点只消费 [snaps
