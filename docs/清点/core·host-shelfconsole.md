# core / host/shelfconsole 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfconsoleHost` class，`core/host/shelfconsole/ShelfconsoleHost.kt:17`，文件 245 行 —— 书架托台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托台数与出挑比 钳制、陈列纵深折算与倾斜判定收口在本类，接线侧只能发
- `ConsoleSpec` data class，`core/host/shelfconsole/ShelfconsoleModel.kt:14`，文件 73 行 —— 托台规格（不可变，外部只读）。 @property bracketCount 托台数，钳到 [1, 16]，越界计 clamped（判据①）
- `ConsoleState` data class，`core/host/shelfconsole/ShelfconsoleModel.kt:26`，文件 73 行 —— 托台状态快照（不可变，外部只读）。 @property spec 当前托台规格。 @property depth 陈列纵深 = min(1,
- `ShelfconsoleEvent` sealed interface，`core/host/shelfconsole/ShelfconsoleModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，托台数  出挑比钳制与倾斜判定规则收口在 [ShelfconsoleHost]。 *
- `ShelfconsoleMark` enum class，`core/host/shelfconsole/ShelfconsoleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  层级钳制  托台倾斜  空态或 Failed 拒入  非有限输入  重复幂等。 *
- `ShelfconsoleStage` enum class，`core/host/shelfconsole/ShelfconsoleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tilted） Empty（未设托台） Failed。 *
- `ShelfconsoleStats` data class，`core/host/shelfconsole/ShelfconsoleStats.kt:12`，文件 36 行 —— 书架托台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
