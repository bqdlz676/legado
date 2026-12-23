# core / host/windowlattice 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `WindowLatticeHost` class，`core/host/windowlattice/WindowLatticeHost.kt:24`，文件 241 行 —— 窗棂格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，收格与校验规则 收口在本类，接线侧只能发事件不能就地改状态；适用条件：
- `LatticeCell` data class，`core/host/windowlattice/WindowLatticeModel.kt:15`，文件 78 行 —— 窗棂格点（归一化之后不可变，外部只读）。 @property row 行号，落在当前网格行区间内（判据③）。 @property col 列
- `LatticeState` data class，`core/host/windowlattice/WindowLatticeModel.kt:28`，文件 78 行 —— 窗棂状态快照（不可变，外部只读）。 @property cells 校验去重之后的格点序列。 @property rows 网格行数，钳到 
- `WindowLatticeEvent` sealed interface，`core/host/windowlattice/WindowLatticeModel.kt:35`，文件 78 行 —— 事件封闭集合：窗棂侧发动作，收格与校验规则收口在 [WindowLatticeHost]。 *
- `LatticeMark` enum class，`core/host/windowlattice/WindowLatticeModel.kt:51`，文件 78 行 —— 本包内收口标记：常规接受  越界钳制  超额收格  越界丢弃  重复去重  不存在拒入。 *
- `LatticeStage` enum class，`core/host/windowlattice/WindowLatticeModel.kt:72`，文件 78 行 —— 宿主四态：Ready  Degraded（有 clamped  trimmed  dropped  deduped） Empty（未铺格） 
- `WindowLatticeStats` data class，`core/host/windowlattice/WindowLatticeStats.kt:12`，文件 38 行 —— 窗棂格统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
