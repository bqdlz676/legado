# core / host/shelfvoussoir 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfvoussoirHost` class，`core/host/shelfvoussoir/ShelfvoussoirHost.kt:23`，文件 257 行 —— 楔拱石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，楔数  灰缝钳制、 密实度折算与错缝判定收口在本类，接线侧只能发事件不
- `VoussoirSpec` data class，`core/host/shelfvoussoir/ShelfvoussoirModel.kt:14`，文件 73 行 —— 楔拱石规格（不可变，外部只读）。 @property voussoirCount 楔数，钳到 [3, 31]（判据①）。 @property
- `VoussoirState` data class，`core/host/shelfvoussoir/ShelfvoussoirModel.kt:26`，文件 73 行 —— 楔拱石状态快照（不可变，外部只读）。 @property spec 当前楔拱石规格；未设楔数时楔数恒下限 3、灰缝恒下限 1（判据⑥ Emp
- `ShelfvoussoirEvent` sealed interface，`core/host/shelfvoussoir/ShelfvoussoirModel.kt:33`，文件 73 行 —— 事件封闭集合：楔拱石发动作，楔数  灰缝规则收口在 [ShelfvoussoirHost]。 *
- `ShelfvoussoirMark` enum class，`core/host/shelfvoussoir/ShelfvoussoirModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  错缝  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfvoussoirStage` enum class，`core/host/shelfvoussoir/ShelfvoussoirModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  misaligned） Empty（未设楔数） Failed。 *
- `ShelfvoussoirStats` data class，`core/host/shelfvoussoir/ShelfvoussoirStats.kt:12`，文件 36 行 —— 楔拱石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
