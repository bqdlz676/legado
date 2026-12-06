# core / host/reviewpanel 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReviewPanelHost` class，`core/host/reviewpanel/ReviewPanelHost.kt:23`，文件 163 行 —— 评论面板迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - stars 钳到 [1,5]，越界计 clamped； - sent
- `Sentiment` enum class，`core/host/reviewpanel/ReviewPanelModel.kt:15`，文件 97 行 —— 评论情感倾向；最终以 stars 推导值为准，外部传入值仅作对照。 *
- `Review` data class，`core/host/reviewpanel/ReviewPanelModel.kt:30`，文件 97 行 —— 单条读者评论。 @property id 评论唯一标识。 @property user 读者昵称。 @property stars 星级，归
- `ReviewState` data class，`core/host/reviewpanel/ReviewPanelModel.kt:45`，文件 97 行 —— 评论面板不可变快照。 @property reviews 归一化后的评论全量；可见筛选  排序由 Host 读取时施加。 @property
- `ReviewEvent` sealed interface，`core/host/reviewpanel/ReviewPanelModel.kt:52`，文件 97 行 —— 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [ReviewState]。 *
- `ReviewMark` enum class，`core/host/reviewpanel/ReviewPanelModel.kt:70`，文件 97 行 —— 事件处置标记：最近一次事件被 Host 如何收口。 *
- `ReviewStage` enum class，`core/host/reviewpanel/ReviewPanelModel.kt:91`，文件 97 行 —— 宿主显式状态：Ready  Degraded（有 clamped  derived  fallback） Empty（无评论） Failed
- `ReviewPanelStats` data class，`core/host/reviewpanel/ReviewPanelStats.kt:16`，文件 40 行 —— 评论面板统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - reject
