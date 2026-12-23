# core / host/shelftorus2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Shelftorus2Host` class，`core/host/shelftorus2/Shelftorus2Host.kt:22`，文件 231 行 —— 圆环线脚第二版状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，系数  珠串数钳制与成珠判定收口在本类，接线侧只能发事件不能就
- `Torus2Spec` data class，`core/host/shelftorus2/Shelftorus2Model.kt:25`，文件 84 行 —— 环线规格（不可变，外部只读）。 @property bulgeFactor 鼓出系数，归一到 [0, 1]（判据①）。 @property 
- `Torus2State` data class，`core/host/shelftorus2/Shelftorus2Model.kt:37`，文件 84 行 —— 环线状态快照（不可变，外部只读）。 @property spec 当前环线规格；未发事件时两维取构造入参钳制后的值（判据⑥ Flat 口径）
- `Torus2Event` sealed interface，`core/host/shelftorus2/Shelftorus2Model.kt:44`，文件 84 行 —— 事件封闭集合：环线侧发动作，系数  珠串数钳制与成珠判定收口在 [Shelftorus2Host]。 *
- `Torus2Mark` enum class，`core/host/shelftorus2/Shelftorus2Model.kt:57`，文件 84 行 —— 本包内收口标记：常规接受  越界钳制  成珠  同参幂等  拒入  非有限输入进 INVALID。 *
- `Torus2Stage` enum class，`core/host/shelftorus2/Shelftorus2Model.kt:78`，文件 84 行 —— 宿主四态：Flat（未发事件） Bulged（设过未成珠） Beaded（成珠） Reset（复位后）。 *
- `Shelftorus2Stats` data class，`core/host/shelftorus2/Shelftorus2Stats.kt:14`，文件 68 行 —— 圆环线脚第二版统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离， Host 迁移不读统计；适用条件：后续壳层接线观测
