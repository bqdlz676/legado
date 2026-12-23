# core / host/shelfsoccus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfsoccusHost` class，`core/host/shelfsoccus/ShelfsoccusHost.kt:23`，文件 262 行 —— 轻履状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，鞋底  贴合钳制、 轻捷折算与打滑判定收口在本类，接线侧只能发事件不能就
- `SoccusSpec` data class，`core/host/shelfsoccus/ShelfsoccusModel.kt:14`，文件 73 行 —— 轻履规格（不可变，外部只读）。 @property soleThicknessMm 鞋底厚（毫米），钳到 [2, 25]（判据①）。 @pr
- `SoccusState` data class，`core/host/shelfsoccus/ShelfsoccusModel.kt:26`，文件 73 行 —— 轻履状态快照（不可变，外部只读）。 @property spec 当前轻履规格；未设鞋底时厚恒 2、贴合恒 0（判据⑥ Empty 口径）。
- `ShelfsoccusEvent` sealed interface，`core/host/shelfsoccus/ShelfsoccusModel.kt:33`，文件 73 行 —— 事件封闭集合：轻履发动作，步履规则收口在 [ShelfsoccusHost]。 *
- `ShelfsoccusMark` enum class，`core/host/shelfsoccus/ShelfsoccusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  打滑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfsoccusStage` enum class，`core/host/shelfsoccus/ShelfsoccusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  slip） Empty（未设鞋底） Failed。 *
- `ShelfsoccusStats` data class，`core/host/shelfsoccus/ShelfsoccusStats.kt:12`，文件 36 行 —— 轻履统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
