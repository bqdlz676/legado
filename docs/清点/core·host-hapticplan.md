# core / host/hapticplan 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `HapticPlanHost` class，`core/host/hapticplan/HapticPlanHost.kt:25`，文件 197 行 —— 触感计划状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §4 判据）： - 固定序列：LONG_PRESS 单 MEDIUM 40
- `HapticKind` enum class，`core/host/hapticplan/HapticPlanModel.kt:9`，文件 82 行 —— 触感种类；未知来源以 null 进入事件，由 Host 落 Degraded。 *
- `Strength` enum class，`core/host/hapticplan/HapticPlanModel.kt:18`，文件 82 行 ⚠同名2处 —— 强度档位；序列内只许非递减：LIGHT < MEDIUM < HEAVY。 *
- `Pulse` data class，`core/host/hapticplan/HapticPlanModel.kt:31`，文件 82 行 —— 一次脉冲。 @property atMs 脉冲起点（毫秒），由事件携带的 atMs 派生，不读系统时钟。 @property strengt
- `HapticPlan` data class，`core/host/hapticplan/HapticPlanModel.kt:38`，文件 82 行 —— 当前触感计划（不可变，外部只读）。 *
- `HapticEvent` sealed interface，`core/host/hapticplan/HapticPlanModel.kt:43`，文件 82 行 —— 事件封闭集合：上层发动作，迁移规则收口在 [HapticPlanHost]。 *
- `HapticMark` enum class，`core/host/hapticplan/HapticPlanModel.kt:55`，文件 82 行 —— 最近一次事件的处置标记。 *
- `HapticStage` enum class，`core/host/hapticplan/HapticPlanModel.kt:76`，文件 82 行 —— 宿主四态：Ready  Empty（计划为空） Degraded（未知种类 → 空计划） Failed（携带 reason）。 *
- `HapticPlanStats` data class，`core/host/hapticplan/HapticPlanStats.kt:11`，文件 33 行 —— 触感计划统计只读快照（累计计数，不参与状态判定）。 口径（对齐派单 §5 统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事
