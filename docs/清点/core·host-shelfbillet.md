# core / host/shelfbillet 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbilletHost` class，`core/host/shelfbillet/ShelfbilletHost.kt:23`，文件 258 行 —— 线脚条状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，条数  间距钳制、 节奏折算与断续判定收口在本类，接线侧只能发事件不能
- `BilletSpec` data class，`core/host/shelfbillet/ShelfbilletModel.kt:14`，文件 73 行 —— 线脚条规格（不可变，外部只读）。 @property billetCount 条数，钳到 [4, 40]（判据①）。 @property s
- `BilletState` data class，`core/host/shelfbillet/ShelfbilletModel.kt:26`，文件 73 行 —— 线脚条状态快照（不可变，外部只读）。 @property spec 当前线脚条规格；未设条数时条数恒 4、间距恒 5（判据⑥ Empty 口
- `ShelfbilletEvent` sealed interface，`core/host/shelfbillet/ShelfbilletModel.kt:33`，文件 73 行 —— 事件封闭集合：线脚条发动作，节奏规则收口在 [ShelfbilletHost]。 *
- `ShelfbilletMark` enum class，`core/host/shelfbillet/ShelfbilletModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断续  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfbilletStage` enum class，`core/host/shelfbillet/ShelfbilletModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  broken） Empty（未设条数） Failed。 *
- `ShelfbilletStats` data class，`core/host/shelfbillet/ShelfbilletStats.kt:12`，文件 36 行 —— 线脚条统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
