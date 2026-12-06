# core / host/sandboxturn 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 3 个。

- `SandboxTurnHost` class，`core/host/sandboxturn/SandboxTurnHost.kt:23`，文件 241 行 —— 沙盘回合阵营对峙迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - [SandboxTurnEvent.Advance] 只把 
- `Faction` data class，`core/host/sandboxturn/SandboxTurnModel.kt:19`，文件 84 行 —— 阵营。 @property id 阵营唯一标识，结算增量按此键对位。 @property name 展示名，不参与判定。 @property
- `TurnState` data class，`core/host/sandboxturn/SandboxTurnModel.kt:34`，文件 84 行 ⚠同名2处 —— 回合状态快照（不可变）。 @property round 已完成结算的回合数；[pending] 为 true 表示回合已推进、尚未结算。 
- `SandboxTurnEvent` sealed interface，`core/host/sandboxturn/SandboxTurnModel.kt:42`，文件 84 行 —— 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [TurnState]。 *
- `TurnMark` enum class，`core/host/sandboxturn/SandboxTurnModel.kt:60`，文件 84 行 ⚠同名2处 —— 事件处置标记：最近一次事件被 Host 如何收口。 *
- `TurnStage` enum class，`core/host/sandboxturn/SandboxTurnModel.kt:78`，文件 84 行 ⚠同名2处 —— 宿主显式状态：Ready  Degraded（发生过钳制） Empty（无阵营表） Failed（不可解释的坏状态）。 *
- `SandboxTurnStats` data class，`core/host/sandboxturn/SandboxTurnStats.kt:15`，文件 37 行 —— 沙盘回合统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - reject
