# core / host/chapterprefetch 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ChapterPrefetchHost` class，`core/host/chapterprefetch/ChapterPrefetchHost.kt:26`，文件 218 行 —— 章节预取状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 窗口候选序固定为 center+1、center-1、cent
- `PrefetchState` data class，`core/host/chapterprefetch/ChapterPrefetchModel.kt:30`，文件 108 行 —— 预取状态快照（不可变，外部只读）。 @property center 当前阅读章下标；-1 表示尚未设章（Empty 态）。 @proper
- `PrefetchEvent` sealed interface，`core/host/chapterprefetch/ChapterPrefetchModel.kt:55`，文件 108 行 —— 预取事件封闭集合：阅读侧发动作，迁移规则收口在 [ChapterPrefetchHost]。 *
- `PrefetchStage` enum class，`core/host/chapterprefetch/ChapterPrefetchModel.kt:81`，文件 108 行 —— 宿主显式状态。 [Ready] 常规预取中；[Degraded] 存在失败但尚未永久跳过的章（待重试）； [Empty] 尚未设章或当前无任
- `PrefetchMark` enum class，`core/host/chapterprefetch/ChapterPrefetchModel.kt:89`，文件 108 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `ChapterPrefetchStats` data class，`core/host/chapterprefetch/ChapterPrefetchStats.kt:14`，文件 36 行 —— 章节预取统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
