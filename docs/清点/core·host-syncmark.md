# core / host/syncmark 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `SyncMarkHost` class，`core/host/syncmark/SyncMarkHost.kt:21`，文件 201 行 —— 书签  高亮  笔记同步状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：[SyncMarkEvent.Mark
- `MarkKind` enum class，`core/host/syncmark/SyncMarkModel.kt:9`，文件 92 行 ⚠同名2处 —— 标记类型：书签  高亮  笔记。 *
- `MarkItem` data class，`core/host/syncmark/SyncMarkModel.kt:26`，文件 92 行 —— 单条标记（不可变）。 @property id 标记标识；与 [bookId] 复合构成条目键，同 id 不同书视为不同条目。 @prope
- `MarkState` data class，`core/host/syncmark/SyncMarkModel.kt:43`，文件 92 行 ⚠同名2处 —— 同步快照（不可变，外部只读）。 @property items 当前标记列表。 @property pendingPush 待推送条数（本地
- `SyncMarkEvent` sealed interface，`core/host/syncmark/SyncMarkModel.kt:50`，文件 92 行 —— 事件封闭集合：同步壳层发动作，迁移规则收口在 [SyncMarkHost]。 *
- `SyncMarkTag` enum class，`core/host/syncmark/SyncMarkModel.kt:71`，文件 92 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `SyncMarkStage` enum class，`core/host/syncmark/SyncMarkModel.kt:86`，文件 92 行 —— 宿主显式状态。 - [Ready] 常规； - [Degraded] 合并出现平局取远端； - [Empty] 无标记； - [Failed
- `SyncMarkStats` data class，`core/host/syncmark/SyncMarkStats.kt:11`，文件 39 行 —— 标记同步统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 清单中不存在的 id； 非法数、钳
