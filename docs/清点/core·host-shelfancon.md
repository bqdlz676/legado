# core / host/shelfancon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfanconHost` class，`core/host/shelfancon/ShelfanconHost.kt:22`，文件 244 行 —— 卷轴托状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托臂与涡卷 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：
- `AnconSpec` data class，`core/host/shelfancon/ShelfanconModel.kt:14`，文件 73 行 —— 托臂规格（不可变，外部只读）。 @property armLengthMm 托臂长（毫米），钳到 [10, 400]（判据①）。 @prop
- `AnconState` data class，`core/host/shelfancon/ShelfanconModel.kt:26`，文件 73 行 —— 托臂状态快照（不可变，外部只读）。 @property spec 当前托臂规格；无托况时托臂长恒 10、圈数恒 0（判据⑥ Empty 口径
- `ShelfanconEvent` sealed interface，`core/host/shelfancon/ShelfanconModel.kt:33`，文件 73 行 —— 事件封闭集合：封面侧发动作，托臂规则收口在 [ShelfanconHost]。 *
- `ShelfanconMark` enum class，`core/host/shelfancon/ShelfanconModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  外倾置位  同参幂等  空态拒入  非法输入进 Failed。 *
- `ShelfanconStage` enum class，`core/host/shelfancon/ShelfanconModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  leaning） Empty（未设托臂） Failed。 *
- `ShelfanconStats` data class，`core/host/shelfancon/ShelfanconStats.kt:12`，文件 36 行 —— 卷轴托统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
