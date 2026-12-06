# core / host/shelfmeasure 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ShelfmeasureHost` class，`core/host/shelfmeasure/ShelfmeasureHost.kt:23`，文件 236 行 —— 书架侧板刻度量尺状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层高钳制、 步距折算与拥挤判定收口在本类，接线侧只能发事件不
- `MeasureSpec` data class，`core/host/shelfmeasure/ShelfmeasureModel.kt:14`，文件 73 行 ⚠同名2处 —— 量尺规格（不可变，外部只读）。 @property tierHeightDp 单层侧板高度（dp），钳到 [60, 400]（判据①）。 @
- `MeasureState` data class，`core/host/shelfmeasure/ShelfmeasureModel.kt:26`，文件 73 行 —— 量尺状态快照（不可变，外部只读）。 @property spec 当前量尺规格；未设层高时高度恒 0、书数 0（判据⑥ Empty 口径）。
- `ShelfmeasureEvent` sealed interface，`core/host/shelfmeasure/ShelfmeasureModel.kt:33`，文件 73 行 —— 事件封闭集合：书架侧发动作，刻度规则收口在 [ShelfmeasureHost]。 *
- `ShelfmeasureMark` enum class，`core/host/shelfmeasure/ShelfmeasureModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拥挤  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfmeasureStage` enum class，`core/host/shelfmeasure/ShelfmeasureModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crowded） Empty（未设层高） Failed。 *
- `ShelfmeasureStats` data class，`core/host/shelfmeasure/ShelfmeasureStats.kt:12`，文件 36 行 —— 书架量尺统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
