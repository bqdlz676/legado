# core / host/shelfoven 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfovenHost` class，`core/host/shelfoven/ShelfovenHost.kt:23`，文件 196 行 —— 书架烘托状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 未进入书架时收到 [ShelfovenEvent.Tick
- `OvenSpec` data class，`core/host/shelfoven/ShelfovenModel.kt:17`，文件 75 行 —— 烘托规格（不可变，外部只读）。 @property elapsedMs 自进入书架起经过的毫秒数，由 Tick 以 (nowMs - atM
- `OvenState` data class，`core/host/shelfoven/ShelfovenModel.kt:29`，文件 75 行 —— 烘托状态快照（不可变，外部只读）。 @property spec 归一化之后的规格。 @property glow 暖光亮度，钳到 [0, 
- `ShelfovenEvent` sealed interface，`core/host/shelfoven/ShelfovenModel.kt:36`，文件 75 行 —— 事件封闭集合：进入书架、心跳计时、离开书架、复位；迁移规则收口在 [ShelfovenHost]。 *
- `ShelfovenMark` enum class，`core/host/shelfoven/ShelfovenModel.kt:51`，文件 75 行 —— 处置标记：常规接受  未进入空跳  越界钳制  落定  拒入。 *
- `ShelfovenStage` enum class，`core/host/shelfoven/ShelfovenModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded(有 clamped)  Empty(未进入)  Failed(携带 reason)。 *
- `ShelfovenStats` data class，`core/host/shelfoven/ShelfovenStats.kt:10`，文件 34 行 —— 书架烘托统计只读快照（累计计数，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = nowMs 早于 atMs  
