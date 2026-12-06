# core / host/readrestore 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ReadRestoreHost` class，`core/host/readrestore/ReadRestoreHost.kt:21`，文件 172 行 —— 重启恢复与撤销状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §4 判据）： - [Save] 入栈，撤销栈深度上限 [MAX_D
- `Snapshot` data class，`core/host/readrestore/ReadRestoreModel.kt:16`，文件 68 行 —— 阅读位置快照。 @property bookId 书号；空白视为非法输入。 @property chapterIndex 章节下标。 @pr
- `RestoreState` data class，`core/host/readrestore/ReadRestoreModel.kt:30`，文件 68 行 ⚠同名2处 —— 恢复状态快照。 @property current 当前生效快照；null 表示无保存记录。 @property undoStack 撤销栈
- `RestoreEvent` sealed interface，`core/host/readrestore/ReadRestoreModel.kt:37`，文件 68 行 —— 事件封闭集合：阅读侧发动作，迁移规则收口在 [ReadRestoreHost]。 *
- `RestoreMark` enum class，`core/host/readrestore/ReadRestoreModel.kt:59`，文件 68 行 —— 本包内收口标记。 [PLAIN] 常规；[REJECTED] 栈空撤销  未命中取回被拒；[EVICTED] 超上限逐出最旧； [DEDUP
- `RestoreStage` enum class，`core/host/readrestore/ReadRestoreModel.kt:62`，文件 68 行 —— 宿主四态：Ready  Degraded（有被逐出的撤销项） Empty（无保存记录） Failed（携带 reason）。 *
- `ReadRestoreStats` data class，`core/host/readrestore/ReadRestoreStats.kt:11`，文件 37 行 —— 恢复  撤销统计只读快照（累计计数，不参与状态判定）。 口径（对齐 §5 三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一
