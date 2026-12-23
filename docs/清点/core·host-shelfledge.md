# core / host/shelfledge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfledgeHost` class，`core/host/shelfledge/ShelfledgeHost.kt:23`，文件 250 行 —— 书架压条状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，压条厚度  书宽钳制、 挡书率折算与塌边判定收口在本类，接线侧只能发
- `LedgeSpec` data class，`core/host/shelfledge/ShelfledgeModel.kt:14`，文件 73 行 ⚠同名2处 —— 压条规格（不可变，外部只读）。 @property stripThickMm 压条厚度 mm，钳到 [0.5, 6]，越界计 clamped
- `LedgeState` data class，`core/host/shelfledge/ShelfledgeModel.kt:26`，文件 73 行 ⚠同名2处 —— 压条状态快照（不可变，外部只读）。 @property spec 当前压条规格；未设压条时厚度 0、书宽 0（判据⑥ Empty 口径）。 
- `ShelfledgeEvent` sealed interface，`core/host/shelfledge/ShelfledgeModel.kt:33`，文件 73 行 —— 事件封闭集合：书架侧发动作，挡书率与塌边规则收口在 [ShelfledgeHost]。 *
- `ShelfledgeMark` enum class，`core/host/shelfledge/ShelfledgeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  塌边  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfledgeStage` enum class，`core/host/shelfledge/ShelfledgeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sags） Empty（未设压条） Failed。 *
- `ShelfledgeStats` data class，`core/host/shelfledge/ShelfledgeStats.kt:12`，文件 36 行 —— 书架压条统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
