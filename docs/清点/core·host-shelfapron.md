# core / host/shelfapron 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfapronHost` class，`core/host/shelfapron/ShelfapronHost.kt:23`，文件 266 行 —— 书架裙板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，裙板高  离地隙钳制、 防尘折算与碍脚判定收口在本类，接线侧只能发事
- `ShelfapronSpec` data class，`core/host/shelfapron/ShelfapronModel.kt:14`，文件 73 行 —— 裙板规格（不可变，外部只读）。 @property apronHeightMm 裙板高（mm），钳到 [0, 200]（判据①）。 @pro
- `ShelfapronState` data class，`core/host/shelfapron/ShelfapronModel.kt:26`，文件 73 行 —— 裙板状态快照（不可变，外部只读）。 @property spec 当前裙板规格；未设裙板高时裙板高恒 0、离地隙恒 0（判据⑥ Empty 
- `ShelfapronEvent` sealed interface，`core/host/shelfapron/ShelfapronModel.kt:33`，文件 73 行 —— 事件封闭集合：书架裙板发动作，裙板高  离地隙规则收口在 [ShelfapronHost]。 *
- `ShelfapronMark` enum class，`core/host/shelfapron/ShelfapronModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  碍脚  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfapronStage` enum class，`core/host/shelfapron/ShelfapronModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  toeStub） Empty（未设裙板高） Failed。 *
- `ShelfapronStats` data class，`core/host/shelfapron/ShelfapronStats.kt:12`，文件 36 行 —— 书架裙板统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
