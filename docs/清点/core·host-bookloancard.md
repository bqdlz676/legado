# core / host/bookloancard 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookLoanCardResult` data class，`core/host/bookloancard/BookLoanCardHost.kt:21`，文件 182 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的借阅快照 @param mark 判定标
- `BookLoanCardHost` class，`core/host/bookloancard/BookLoanCardHost.kt:39`，文件 182 行 —— 借书卡片状态机（纯 JVM，无渲染、无系统时钟）。 迁移口径（对应派单判据）： - 判据①：dueMs < outMs 的记录视为脏数据丢弃
- `LoanRecord` data class，`core/host/bookloancard/BookLoanCardModel.kt:12`，文件 77 行 —— 一条借书记录（不可变值对象）。 @param bookKey 书籍唯一键；同键多条记录由 Host 按借出时间归一 @param borro
- `LoanState` data class，`core/host/bookloancard/BookLoanCardModel.kt:26`，文件 77 行 —— 借书卡片只读快照：当前在册记录 + 逾期判定所用参照时刻。 @param records 已过滤脏数据、已按 bookKey 归一、已兜底借
- `BookLoanCardEvent` sealed interface，`core/host/bookloancard/BookLoanCardModel.kt:37`，文件 77 行 —— 借书卡片状态机输入事件封闭集合。 视觉层只把借阅行为与批量装载翻译成这些事件；归一与判定全部收口在 [BookLoanCardHost]，外
- `BookLoanCardMark` enum class，`core/host/bookloancard/BookLoanCardModel.kt:60`，文件 77 行 —— 事件处置标记：OK 正常通过；REJECTED 被规则拦截；DROPPED 脏数据；OVERWRITE 同键归一；FILLED 借阅人兜底。
- `BookLoanCardStage` enum class，`core/host/bookloancard/BookLoanCardModel.kt:70`，文件 77 行 —— 宿主显式四态：Ready  Degraded  Empty  Failed。 *
- `BookLoanCardStats` data class，`core/host/bookloancard/BookLoanCardStats.kt:17`，文件 87 行 —— 借书卡片状态机只读累计统计：事件总数、被拒数、脏数据数、同键归一数、 借阅人兜底数、当前逾期在册数。 为什么独立于判定：统计只做累计上报，不
- `BookLoanCardStatsRecorder` class，`core/host/bookloancard/BookLoanCardStats.kt:44`，文件 87 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
