# core / host/backupworker 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BackupWorkerHost` class，`core/host/backupworker/BackupWorkerHost.kt:21`，文件 220 行 —— 备份分片工作状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：totalBytes = 所有 chunk byt
- `WorkPhase` enum class，`core/host/backupworker/BackupWorkerModel.kt:13`，文件 85 行 —— 工作相位五态。 [IDLE] 未开工或计划已复位；[RUNNING] 进行中；[PAUSED] 已暂停； [DONE] 全部分片完成；[FA
- `WorkChunk` data class，`core/host/backupworker/BackupWorkerModel.kt:28`，文件 85 行 —— 分片。 @property id 分片标识；不存在  已完成的 id 在 [BackupWorkerHost] 接单时被拒。 @proper
- `WorkState` data class，`core/host/backupworker/BackupWorkerModel.kt:42`，文件 85 行 —— 工作状态快照（不可变，外部只读）。 @property phase 当前相位。 @property chunks 分片清单，顺序与计划一致。
- `BackupWorkerEvent` sealed interface，`core/host/backupworker/BackupWorkerModel.kt:50`，文件 85 行 —— 事件封闭集合：上层发动作，迁移规则收口在 [BackupWorkerHost]。 *
- `BackupWorkerMark` enum class，`core/host/backupworker/BackupWorkerModel.kt:78`，文件 85 行 —— 本包内收口标记。 [PLAIN] 常规；[REJECTED] 不存在  已完成  暂停态丢弃；[INVALID] 非法分片输入； [CLAM
- `BackupWorkerStats` data class，`core/host/backupworker/BackupWorkerStats.kt:12`，文件 36 行 —— 备份分片工作统计快照（只读累计，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
