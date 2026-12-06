# core / host/shelfvalance 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfvalanceHost` class，`core/host/shelfvalance/ShelfvalanceHost.kt:23`，文件 265 行 —— 书架挡帘状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，帘长  帘重钳制、 遮尘率折算与拖地判定收口在本类，接线侧只能发事件
- `ValanceSpec` data class，`core/host/shelfvalance/ShelfvalanceModel.kt:14`，文件 73 行 —— 挡帘规格（不可变，外部只读）。 @property curtainLengthMm 帘长（毫米），钳到 [50, 400]（判据①）。 @p
- `ValanceState` data class，`core/host/shelfvalance/ShelfvalanceModel.kt:26`，文件 73 行 —— 挡帘状态快照（不可变，外部只读）。 @property spec 当前挡帘规格；未设帘长时帘长恒 0、帘重 0（判据⑥ Empty 口径）。
- `ShelfvalanceEvent` sealed interface，`core/host/shelfvalance/ShelfvalanceModel.kt:33`，文件 73 行 —— 事件封闭集合：挡帘发动作，帘长  帘重规则收口在 [ShelfvalanceHost]。 *
- `ShelfvalanceMark` enum class，`core/host/shelfvalance/ShelfvalanceModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拖地  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfvalanceStage` enum class，`core/host/shelfvalance/ShelfvalanceModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dragging） Empty（未设帘长） Failed。 *
- `ShelfvalanceStats` data class，`core/host/shelfvalance/ShelfvalanceStats.kt:12`，文件 36 行 —— 书架挡帘统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
