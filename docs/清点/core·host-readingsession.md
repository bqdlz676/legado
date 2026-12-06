# core / host/readingsession 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingSessionHost` class，`core/host/readingsession/ReadingSessionHost.kt:23`，文件 244 行 —— 阅读会话状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - [SessionEvent.Begin] 已有开口会话时先把旧
- `SessionState` data class，`core/host/readingsession/ReadingSessionModel.kt:28`，文件 95 行 —— 阅读会话快照（不可变，外部只读）。 @property bookId 当前开口会话所属书号；null 表示无会话。 @property st
- `SessionEvent` sealed interface，`core/host/readingsession/ReadingSessionModel.kt:49`，文件 95 行 —— 阅读会话事件封闭集合：迁移规则收口在 [ReadingSessionHost]。 *
- `SessionMark` enum class，`core/host/readingsession/ReadingSessionModel.kt:71`，文件 95 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `SessionStage` enum class，`core/host/readingsession/ReadingSessionModel.kt:89`，文件 95 行 —— 宿主显式状态。 [Ready] 正常记账；[Degraded] 出现过 invalid 或 rolled；[Empty] 无开口会话；[Fa
- `ReadingSessionStats` data class，`core/host/readingsession/ReadingSessionStats.kt:14`，文件 36 行 —— 阅读会话统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
