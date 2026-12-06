# core / host/shelfhinge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfhingeHost` class，`core/host/shelfhinge/ShelfhingeHost.kt:24`，文件 242 行 —— 书铰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，负荷比  双铰 公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改
- `HingeSpec` data class，`core/host/shelfhinge/ShelfhingeModel.kt:15`，文件 75 行 —— 书铰规格（不可变，外部只读）。 @property openDeg 箱盖开合角度（度），钳到 [0,180]，越界计 clamped（判据①
- `HingeState` data class，`core/host/shelfhinge/ShelfhingeModel.kt:27`，文件 75 行 —— 书铰状态快照（不可变，外部只读）。 @property spec 当前开合角度与书重；未设角度时为 Empty（判据⑥）。 @propert
- `ShelfhingeEvent` sealed interface，`core/host/shelfhinge/ShelfhingeModel.kt:34`，文件 75 行 —— 事件封闭集合：设开合角  设书重  复位；钳制、双铰与幂等规则收口在 [ShelfhingeHost]。 *
- `ShelfhingeMark` enum class，`core/host/shelfhinge/ShelfhingeModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  角度或重量钳制  双铰触发  连续相同幂等  拒入  非法输入。 *
- `ShelfhingeStage` enum class，`core/host/shelfhinge/ShelfhingeModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  doubleHinge） Empty（未设角度） Failed。 *
- `ShelfhingeStats` data class，`core/host/shelfhinge/ShelfhingeStats.kt:13`，文件 39 行 —— 书铰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
