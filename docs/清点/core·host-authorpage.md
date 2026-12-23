# core / host/authorpage 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `AuthorPageHost` class，`core/host/authorpage/AuthorPageHost.kt:24`，文件 154 行 —— 作者主页迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - followState 只允许 NONE  FOLLOWING，其他
- `AuthorInfo` data class，`core/host/authorpage/AuthorPageModel.kt:28`，文件 94 行 —— 作者资料。 @property name 作者名。 @property bio 作者简介；null 由 Host 兜底为 [BIO_PLAC
- `AuthorState` data class，`core/host/authorpage/AuthorPageModel.kt:42`，文件 94 行 —— 作者主页不可变快照。 @property info 作者资料；无作者为 null。 @property books 作者名下作品名表。 @p
- `AuthorEvent` sealed interface，`core/host/authorpage/AuthorPageModel.kt:49`，文件 94 行 —— 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [AuthorState]。 *
- `AuthorMark` enum class，`core/host/authorpage/AuthorPageModel.kt:67`，文件 94 行 —— 事件处置标记：最近一次事件被 Host 如何收口。 *
- `AuthorStage` enum class，`core/host/authorpage/AuthorPageModel.kt:88`，文件 94 行 —— 宿主显式状态：Ready  Degraded（有 invalid  reconciled） Empty（无作者） Failed（数据缺失且已
- `AuthorPageStats` data class，`core/host/authorpage/AuthorPageStats.kt:17`，文件 43 行 —— 作者主页统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - reject
