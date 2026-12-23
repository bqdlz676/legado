# core / host/backupsync 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BackupSyncHost` class，`core/host/backupsync/BackupSyncHost.kt:24`，文件 239 行 —— 备份同步迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 修订号比对：本地新于远端需上传，远端新于本地需下载，同号异指纹判冲突
- `SyncPhase` enum class，`core/host/backupsync/BackupSyncModel.kt:20`，文件 109 行 —— 同步阶段：空闲  上传中  下载中  冲突待决  全部完成  失败。 *
- `SyncEntry` data class，`core/host/backupsync/BackupSyncModel.kt:37`，文件 109 行 —— 单条目两侧修订快照。 @property key 条目标识。 @property localRev 本地修订号；本地缺侧记 -1L。 @pr
- `SyncState` data class，`core/host/backupsync/BackupSyncModel.kt:52`，文件 109 行 —— 同步快照（不可变，外部只读）。 @property phase 当前阶段。 @property entries 全部比对条目。 @prope
- `SyncEvent` sealed interface，`core/host/backupsync/BackupSyncModel.kt:71`，文件 109 行 —— 同步事件封闭集合：迁移规则收口在 [BackupSyncHost]。 *
- `SyncMark` enum class，`core/host/backupsync/BackupSyncModel.kt:93`，文件 109 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `BackupSyncStats` data class，`core/host/backupsync/BackupSyncStats.kt:16`，文件 42 行 —— 备份同步统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
