# core / host/shelfbackboard 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbackboardHost` class，`core/host/shelfbackboard/ShelfbackboardHost.kt:24`，文件 244 行 —— 书架背板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，刚度指数折算与 中撑判定、钳制回落规则收口在本类，接线侧只能发事件不
- `BackboardSpec` data class，`core/host/shelfbackboard/ShelfbackboardModel.kt:15`，文件 75 行 —— 书架背板规格（不可变，外部只读）。 @property thicknessMm 背板厚度（毫米），钳到 [3,25]，越界计 clamped
- `BackboardState` data class，`core/host/shelfbackboard/ShelfbackboardModel.kt:27`，文件 75 行 —— 书架背板状态快照（不可变，外部只读）。 @property spec 当前背板厚与柜体宽；未设板厚时为 Empty（判据⑥）。 @prope
- `ShelfbackboardEvent` sealed interface，`core/host/shelfbackboard/ShelfbackboardModel.kt:34`，文件 75 行 —— 事件封闭集合：设板厚  设柜宽  复位；钳制、中撑与幂等规则收口在 [ShelfbackboardHost]。 *
- `ShelfbackboardMark` enum class，`core/host/shelfbackboard/ShelfbackboardModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  板厚或柜宽钳制  需中撑  连续相同幂等  拒入  非法输入。 *
- `ShelfbackboardStage` enum class，`core/host/shelfbackboard/ShelfbackboardModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  midBrace） Empty（未设板厚） Failed。 *
- `ShelfbackboardStats` data class，`core/host/shelfbackboard/ShelfbackboardStats.kt:13`，文件 39 行 —— 书架背板统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
