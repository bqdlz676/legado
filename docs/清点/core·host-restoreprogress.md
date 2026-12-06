# core / host/restoreprogress 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `RestoreProgressHost` class，`core/host/restoreprogress/RestoreProgressHost.kt:21`，文件 159 行 —— 恢复进度状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：[RestoreProgressEvent.StepD
- `RestoreStep` enum class，`core/host/restoreprogress/RestoreProgressModel.kt:12`，文件 68 行 —— 恢复步骤五态，顺序严格单调：SCAN → VALIDATE → EXTRACT → APPLY → VERIFY。 不存在跳步事件；[Res
- `RestoreState` data class，`core/host/restoreprogress/RestoreProgressModel.kt:28`，文件 68 行 ⚠同名2处 —— 恢复状态快照（不可变，外部只读）。 @property step 当前步骤；失败时停在出错步骤，不回退。 @property percent
- `RestoreProgressEvent` sealed interface，`core/host/restoreprogress/RestoreProgressModel.kt:36`，文件 68 行 —— 事件封闭集合：上层发动作，迁移规则收口在 [RestoreProgressHost]。 *
- `RestoreProgressMark` enum class，`core/host/restoreprogress/RestoreProgressModel.kt:61`，文件 68 行 —— 本包内收口标记。 [PLAIN] 常规；[REJECTED] 进度回退  失败未处理时推进被拒；[CLAMPED] 进度越界被钳； [EXH
- `RestoreProgressStats` data class，`core/host/restoreprogress/RestoreProgressStats.kt:12`，文件 38 行 —— 恢复进度统计快照（只读累计，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 =
