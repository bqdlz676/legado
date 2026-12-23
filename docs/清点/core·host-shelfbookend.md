# core / host/shelfbookend 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbookendHost` class，`core/host/shelfbookend/ShelfbookendHost.kt:22`，文件 200 行 —— 书挡状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钳厚与落挡规则 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
- `BookendSpec` data class，`core/host/shelfbookend/ShelfbookendModel.kt:14`，文件 67 行 —— 书挡落点（不可变，外部只读）。 @property afterBook 挡板所靠那本书的 0 基下标（挡板落在该书之前的分卷处，口径见 Ho
- `BookendState` data class，`core/host/shelfbookend/ShelfbookendModel.kt:25`，文件 67 行 —— 书挡状态快照（不可变，外部只读）。 @property specs 落点归一并裁限之后的书挡序列。 @property totalThick
- `ShelfbookendEvent` sealed interface，`core/host/shelfbookend/ShelfbookendModel.kt:31`，文件 67 行 —— 事件封闭集合：书架侧发动作，归一与落点规则收口在 [ShelfbookendHost]。 *
- `ShelfbookendMark` enum class，`core/host/shelfbookend/ShelfbookendModel.kt:41`，文件 67 行 —— 本包内收口标记：常规接受  书厚越界钳制  累计落挡  超量裁末端  非有限拒入  空态拒入。 *
- `ShelfbookendStage` enum class，`core/host/shelfbookend/ShelfbookendModel.kt:61`，文件 67 行 —— 宿主四态：Ready  Degraded（有 clamped  trimmed） Empty（无书） Failed。 *
- `ShelfbookendStats` data class，`core/host/shelfbookend/ShelfbookendStats.kt:13`，文件 39 行 —— 书挡统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
