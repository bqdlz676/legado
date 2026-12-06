# core / host/sfxqueue 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `SfxQueueHost` class，`core/host/sfxqueue/SfxQueueHost.kt:26`，文件 225 行 —— 音效触发队列状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - 优先级表：CONFIRM  ERROR  SUCC
- `SfxKind` enum class，`core/host/sfxqueue/SfxQueueModel.kt:9`，文件 100 行 —— 音效清单 13 项，条目与音效清单一一对应；未知来源以 null 进入事件，由 Host 丢弃。 *
- `SfxRequest` data class，`core/host/sfxqueue/SfxQueueModel.kt:32`，文件 100 行 —— 一条待播  在播请求。 @property kind 音效种类；非空才会入队。 @property atMs 事件携带的到达时刻（毫秒）；节
- `SfxState` data class，`core/host/sfxqueue/SfxQueueModel.kt:45`，文件 100 行 —— 队列快照（不可变，外部只读）。 @property queue 待播队列，队首即下一条要播的。 @property playing 当前正在
- `SfxEvent` sealed interface，`core/host/sfxqueue/SfxQueueModel.kt:52`，文件 100 行 —— 事件封闭集合：上层发动作，迁移规则收口在 [SfxQueueHost]。 *
- `SfxMark` enum class，`core/host/sfxqueue/SfxQueueModel.kt:70`，文件 100 行 —— 最近一次事件的处置标记。 *
- `SfxStage` enum class，`core/host/sfxqueue/SfxQueueModel.kt:94`，文件 100 行 —— 宿主四态：Ready  Degraded（有未知种类被丢弃） Empty（队列空且无在播） Failed（携带 reason）。 *
- `SfxQueueStats` data class，`core/host/sfxqueue/SfxQueueStats.kt:11`，文件 35 行 —— 音效队列统计只读快照（累计计数，不参与状态判定）。 口径（对齐派单 §5 统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事
