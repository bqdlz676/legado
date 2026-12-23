# core / host/shelfvolute 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfvoluteHost` class，`core/host/shelfvolute/ShelfvoluteHost.kt:17`，文件 253 行 —— 书架涡卷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，眼距钳制、 卷势张力折算与塌陷判定收口在本类，接线侧只能发事件不能就
- `VoluteSpec` data class，`core/host/shelfvolute/ShelfvoluteModel.kt:14`，文件 73 行 ⚠同名2处 —— 涡卷规格（不可变，外部只读）。 @property eyeGapMm 卷口眼距（mm），钳到 [4, 40]（判据①）。 @property
- `VoluteState` data class，`core/host/shelfvolute/ShelfvoluteModel.kt:26`，文件 73 行 ⚠同名2处 —— 涡卷状态快照（不可变，外部只读）。 @property spec 当前涡卷规格；未设卷口时眼距恒 0、高度 0（判据⑥ Empty 口径）。
- `ShelfvoluteEvent` sealed interface，`core/host/shelfvolute/ShelfvoluteModel.kt:33`，文件 73 行 —— 事件封闭集合：书架涡卷发动作，涡卷规则收口在 [ShelfvoluteHost]。 *
- `ShelfvoluteMark` enum class，`core/host/shelfvolute/ShelfvoluteModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  塌陷  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfvoluteStage` enum class，`core/host/shelfvolute/ShelfvoluteModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  collapsed） Empty（未设卷口） Failed。 *
- `ShelfvoluteStats` data class，`core/host/shelfvolute/ShelfvoluteStats.kt:12`，文件 36 行 —— 书架涡卷统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
