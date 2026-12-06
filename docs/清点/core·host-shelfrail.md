# core / host/shelfrail 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfrailHost` class，`core/host/shelfrail/ShelfrailHost.kt:22`，文件 229 行 —— 书架挡条状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挡条高  倾角钳制 与妨碍取书判定收口在本类，接线侧只能发事件不能就
- `RailSpec` data class，`core/host/shelfrail/ShelfrailModel.kt:15`，文件 71 行 —— 挡条规格（不可变，外部只读）。 @property railHeightMm 挡条高 mm，钳到 [10, 60]，越界计 clamped（
- `RailState` data class，`core/host/shelfrail/ShelfrailModel.kt:27`，文件 71 行 —— 挡条状态快照（不可变，外部只读）。 @property spec 当前挡条规格。 @property antiFall 防倒率 = min(
- `ShelfrailEvent` sealed interface，`core/host/shelfrail/ShelfrailModel.kt:34`，文件 71 行 —— 事件封闭集合：排版侧发动作，挡条高  倾角钳制与妨碍取书判定规则收口在 [ShelfrailHost]。 *
- `ShelfrailMark` enum class，`core/host/shelfrail/ShelfrailModel.kt:47`，文件 71 行 —— 本包内收口标记：常规接受  层级钳制  妨碍取书  空态或 Failed 拒入  重复幂等。 *
- `ShelfrailStage` enum class，`core/host/shelfrail/ShelfrailModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  blocks） Empty（未设挡条高） Failed。 *
- `ShelfrailStats` data class，`core/host/shelfrail/ShelfrailStats.kt:11`，文件 35 行 —— 书架挡条统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
