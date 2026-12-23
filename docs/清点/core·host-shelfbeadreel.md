# core / host/shelfbeadreel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbeadreelHost` class，`core/host/shelfbeadreel/ShelfbeadreelHost.kt:17`，文件 251 行 —— 书架卷草珠饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，珠列数与卷须长钳制、 连续纹样折算与断卷判定收口在本类，接线侧只
- `BeadreelSpec` data class，`core/host/shelfbeadreel/ShelfbeadreelModel.kt:14`，文件 73 行 —— 卷草珠饰规格（不可变，外部只读）。 @property beadRowCount 珠列数，钳到 [1, 12]，越界计 clamped（判据
- `BeadreelState` data class，`core/host/shelfbeadreel/ShelfbeadreelModel.kt:26`，文件 73 行 —— 卷草珠饰状态快照（不可变，外部只读）。 @property spec 当前珠列数与卷须长；未设珠列时珠列取下限、卷须长取下限（判据⑥ Emp
- `ShelfbeadreelEvent` sealed interface，`core/host/shelfbeadreel/ShelfbeadreelModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，珠列数  卷须长钳制与断卷判定收口在 [ShelfbeadreelHost]。 *
- `ShelfbeadreelMark` enum class，`core/host/shelfbeadreel/ShelfbeadreelModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断卷  同参幂等  拒入  非法输入进 Failed。 *
- `ShelfbeadreelStage` enum class，`core/host/shelfbeadreel/ShelfbeadreelModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  severed） Empty（未设珠列） Failed。 *
- `ShelfbeadreelStats` data class，`core/host/shelfbeadreel/ShelfbeadreelStats.kt:12`，文件 36 行 —— 卷草珠饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
