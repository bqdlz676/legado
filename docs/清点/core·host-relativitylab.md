# core / host/relativitylab 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `RelativityLabHost` class，`core/host/relativitylab/RelativityLabHost.kt:22`，文件 223 行 —— 实验步骤依赖拓扑迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 前置未完成时 [RelativityLabEvent.Run
- `LabStep` data class，`core/host/relativitylab/RelativityLabModel.kt:17`，文件 82 行 —— 实验步骤。 @property id 步骤唯一标识，Run  Skip 按此对位。 @property label 展示名，不参与判定。 @
- `LabState` data class，`core/host/relativitylab/RelativityLabModel.kt:30`，文件 82 行 —— 实验台状态快照（不可变）。 @property steps 已加载的步骤表（原始顺序）。 @property done 已完成步骤 id 集
- `RelativityLabEvent` sealed interface，`core/host/relativitylab/RelativityLabModel.kt:37`，文件 82 行 —— 事件封闭集合：动作只经此进入 Host。 *
- `LabMark` enum class，`core/host/relativitylab/RelativityLabModel.kt:52`，文件 82 行 —— 事件处置标记。 *
- `LabStage` enum class，`core/host/relativitylab/RelativityLabModel.kt:70`，文件 82 行 —— 宿主显式状态：Ready  Degraded（成环或存在阻塞） Empty（未加载） Failed（不可解释的坏状态）。 *
- `LabTerminal` enum class，`core/host/relativitylab/RelativityLabModel.kt:78`，文件 82 行 —— 单列终态：与三态并行，不占 [LabStage]；全部完成或跳过时置 [Done]。 *
- `RelativityLabStats` data class，`core/host/relativitylab/RelativityLabStats.kt:14`，文件 38 行 —— 实验台统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - rejecte
