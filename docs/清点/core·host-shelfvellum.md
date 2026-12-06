# core / host/shelfvellum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfvellumHost` class，`core/host/shelfvellum/ShelfvellumHost.kt:22`，文件 190 行 —— 犊皮衬状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，年代泛黄折算与 绒面钝化规则收口在本类，接线侧只能发事件不能就地改状态
- `VellumSpec` data class，`core/host/shelfvellum/ShelfvellumModel.kt:14`，文件 70 行 —— 犊皮衬规格（不可变，外部只读）。 @property year 成书年代；≤0 视为未知年代，按 2000 处理并计 invalid（判据①
- `VellumState` data class，`core/host/shelfvellum/ShelfvellumModel.kt:26`，文件 70 行 —— 犊皮衬状态快照（不可变，外部只读）。 @property spec 当前规格。 @property yellowing 泛黄度 = min(
- `ShelfvellumEvent` sealed interface，`core/host/shelfvellum/ShelfvellumModel.kt:33`，文件 70 行 —— 事件封闭集合：书架侧发动作，年代折算、绒面钝化规则收口在 [ShelfvellumHost]。 *
- `ShelfvellumMark` enum class，`core/host/shelfvellum/ShelfvellumModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  未知年代  绒面钝化  重复幂等  被拒。 *
- `ShelfvellumStage` enum class，`core/host/shelfvellum/ShelfvellumModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 invalid  dulled） Empty（未设年代） Failed。 *
- `ShelfvellumStats` data class，`core/host/shelfvellum/ShelfvellumStats.kt:12`，文件 36 行 —— 犊皮衬统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
