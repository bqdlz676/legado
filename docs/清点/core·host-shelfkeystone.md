# core / host/shelfkeystone 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfkeystoneHost` class，`core/host/shelfkeystone/ShelfkeystoneHost.kt:23`，文件 254 行 —— 拱顶石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，石数  嵌紧度钳制、 合拢应力折算与错位判定收口在本类，接线侧只能发事
- `KeystoneSpec` data class，`core/host/shelfkeystone/ShelfkeystoneModel.kt:14`，文件 73 行 —— 拱顶石规格（不可变，外部只读）。 @property stoneCount 拱顶石数，钳到 [1, 9]（判据①）。 @property w
- `KeystoneState` data class，`core/host/shelfkeystone/ShelfkeystoneModel.kt:26`，文件 73 行 —— 拱顶石状态快照（不可变，外部只读）。 @property spec 当前拱顶石规格；未设石数时石数恒下限 1、嵌紧度恒下限 0（判据⑥ Em
- `ShelfkeystoneEvent` sealed interface，`core/host/shelfkeystone/ShelfkeystoneModel.kt:33`，文件 73 行 —— 事件封闭集合：拱顶石发动作，石数  嵌紧度规则收口在 [ShelfkeystoneHost]。 *
- `ShelfkeystoneMark` enum class，`core/host/shelfkeystone/ShelfkeystoneModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  错位  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfkeystoneStage` enum class，`core/host/shelfkeystone/ShelfkeystoneModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  slipped） Empty（未设石数） Failed。 *
- `ShelfkeystoneStats` data class，`core/host/shelfkeystone/ShelfkeystoneStats.kt:12`，文件 36 行 —— 拱顶石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
