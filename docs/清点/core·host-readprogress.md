# core / host/readprogress 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadProgressHost` class，`core/host/readprogress/ReadProgressHost.kt:21`，文件 198 行 —— 进度与剩余计算状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §3 判据）： - percent = 已读页数  总页数，恒 ∈ 
- `VolumePlan` data class，`core/host/readprogress/ReadProgressModel.kt:14`，文件 58 行 —— 分卷计划。 @property chapterCount 本卷章数；<=0 视为卷章数缺失。 @property pagesPerChapt
- `ProgressState` data class，`core/host/readprogress/ReadProgressModel.kt:26`，文件 58 行 —— 进度快照。 @property percent 总进度，恒 ∈ [0,1]；总页数为 0 时记 0f，绝不记 NaN。 @property 
- `ProgressEvent` sealed interface，`core/host/readprogress/ReadProgressModel.kt:33`，文件 58 行 —— 事件封闭集合：阅读侧发动作，迁移规则收口在 [ReadProgressHost]。 *
- `ProgressMark` enum class，`core/host/readprogress/ReadProgressModel.kt:49`，文件 58 行 —— 本包内收口标记。 [PLAIN] 常规；[CLAMPED] 下标  剩余页数越界被钳；[INVALID] 空态更新或非法输入； [MISSI
- `ProgressStage` enum class，`core/host/readprogress/ReadProgressModel.kt:52`，文件 58 行 —— 宿主四态：Ready  Degraded（有卷缺页数） Empty（未设计划或总页数为 0） Failed（携带 reason）。 *
- `ReadProgressStats` data class，`core/host/readprogress/ReadProgressStats.kt:11`，文件 35 行 —— 进度统计只读快照（累计计数，不参与状态判定）。 口径（对齐 §5 三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；
