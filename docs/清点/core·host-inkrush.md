# core / host/inkrush 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkrushHost` class，`core/host/inkrush/InkrushHost.kt:23`，文件 239 行 —— 墨蒲状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，簇数钳制、 挺拙折算与倒伏判定收口在本类，接线侧只能发事件不能就地改状态
- `RushSpec` data class，`core/host/inkrush/InkrushModel.kt:14`，文件 73 行 —— 蒲草规格（不可变，外部只读）。 @property clumpCount 蒲叶簇数；钳到 [2, 12]（判据①）。 @property i
- `RushState` data class，`core/host/inkrush/InkrushModel.kt:26`，文件 73 行 —— 蒲草状态快照（不可变，外部只读）。 @property spec 当前蒲草规格；未设蒲叶时簇数恒 2、墨势 0（判据⑥ Empty 口径）。
- `InkrushEvent` sealed interface，`core/host/inkrush/InkrushModel.kt:33`，文件 73 行 —— 事件封闭集合：蒲草侧发动作，挺拙规则收口在 [InkrushHost]。 *
- `InkrushMark` enum class，`core/host/inkrush/InkrushModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  倒伏  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkrushStage` enum class，`core/host/inkrush/InkrushModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  lodged） Empty（未设蒲叶） Failed。 *
- `InkrushStats` data class，`core/host/inkrush/InkrushStats.kt:12`，文件 36 行 —— 墨蒲统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
