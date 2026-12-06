# core / host/shelvesconcheon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelvesconcheonHost` class，`core/host/shelvesconcheon/ShelvesconcheonHost.kt:18`，文件 227 行 —— 檐下垫圈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度  环数钳制 与荷载判定收口在本类，接线侧只能发事件不能就地改状
- `EscutcheonSpec` data class，`core/host/shelvesconcheon/ShelvesconcheonModel.kt:23`，文件 85 行 —— 垫圈规格（不可变，外部只读）。 @property seatDepth 落座深度，归一到 [0, 1]（判据①）。 @property ri
- `EscutcheonState` data class，`core/host/shelvesconcheon/ShelvesconcheonModel.kt:35`，文件 85 行 —— 垫圈状态快照（不可变，外部只读）。 @property spec 当前垫圈规格；未落座时两维取构造入参钳制后的值（判据⑥ Idle 口径）。
- `EscutcheonEvent` sealed interface，`core/host/shelvesconcheon/ShelvesconcheonModel.kt:42`，文件 85 行 —— 事件封闭集合：垫圈侧发动作，深度  环数钳制与荷载判定规则收口在 [ShelvesconcheonHost]。 *
- `EscutcheonMark` enum class，`core/host/shelvesconcheon/ShelvesconcheonModel.kt:58`，文件 85 行 —— 本包内收口标记：常规接受  越界钳制  超载  同参幂等  拒入  非有限输入进 INVALID。 *
- `EscutcheonStage` enum class，`core/host/shelvesconcheon/ShelvesconcheonModel.kt:79`，文件 85 行 —— 宿主四态：Idle（未落座） Seated（落座未超载） Overloaded（荷载超环数） Unseated（落座后起身）。 *
- `ShelvesconcheonStats` data class，`core/host/shelvesconcheon/ShelvesconcheonStats.kt:15`，文件 69 行 —— 檐下垫圈统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移 不读统计；适用条件：后续壳层接线观测打点只
