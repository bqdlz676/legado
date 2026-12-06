# core / host/importqueue 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ImportQueueHost` class，`core/host/importqueue/ImportQueueHost.kt:22`，文件 240 行 —— 导入队列状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：同 path 重复入队判 DUPLICATE 并计 d
- `ImportStatus` enum class，`core/host/importqueue/ImportQueueModel.kt:6`，文件 112 行 —— 导入任务状态：排队  运行中  完成  失败  重复。
- `ImportTask` data class，`core/host/importqueue/ImportQueueModel.kt:30`，文件 112 行 ⚠同名2处 —— 一条导入任务。 @property id 任务唯一标识。 @property path 源文件路径；同路径判重键。 @property na
- `ImportState` data class，`core/host/importqueue/ImportQueueModel.kt:45`，文件 112 行 —— 导入队列快照（不可变，外部只读）。 @property tasks 队列任务清单（顺序与入队一致）。 @property runningId
- `ImportQueueEvent` sealed interface，`core/host/importqueue/ImportQueueModel.kt:57`，文件 112 行 —— 导入队列事件封闭集合：调度侧只负责把入队  启动  收口翻译成事件， 迁移规则收口在 [ImportQueueHost]。
- `ImportMark` enum class，`core/host/importqueue/ImportQueueModel.kt:79`，文件 112 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `ImportStage` enum class，`core/host/importqueue/ImportQueueModel.kt:106`，文件 112 行 —— 宿主显式状态： - [Ready] 常规； - [Degraded] 出现过抢占； - [Empty] 队列为空； - [Failed] 不
- `ImportQueueStats` data class，`core/host/importqueue/ImportQueueStats.kt:14`，文件 36 行 —— 导入队列统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
