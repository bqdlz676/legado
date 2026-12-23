# core / host/readinggoal 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingGoalResult` data class，`core/host/readinggoal/ReadingGoalHost.kt:30`，文件 145 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的目标快照 @param mark 判定标
- `ReadingGoalHost` class，`core/host/readinggoal/ReadingGoalHost.kt:46`，文件 145 行 —— 阅读目标状态机（纯 JVM，无渲染、无系统时钟）。 迁移口径： - 目标字段双向钳制：minutesPerDay ∈ [1, 600]，bo
- `GoalTarget` data class，`core/host/readinggoal/ReadingGoalModel.kt:9`，文件 76 行 —— 阅读目标配置：每日分钟数 + 每月读完本数。 @param minutesPerDay 每日目标阅读分钟数；入参越界由 Host 钳到 [1
- `GoalState` data class，`core/host/readinggoal/ReadingGoalModel.kt:23`，文件 76 行 —— 阅读目标只读快照：当前目标、当日已读、本月已读完、连续达标天数、当日是否已达成。 @param target 当前目标；null 表示尚未设
- `ReadingGoalEvent` sealed interface，`core/host/readinggoal/ReadingGoalModel.kt:37`，文件 76 行 —— 阅读目标状态机输入事件封闭集合。 视觉层只把阅读行为与配置修改翻译成这些事件；迁移规则全部收口在 [ReadingGoalHost]，外部不
- `ReadingGoalMark` enum class，`core/host/readinggoal/ReadingGoalModel.kt:60`，文件 76 行 —— 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 *
- `ReadingGoalStage` enum class，`core/host/readinggoal/ReadingGoalModel.kt:69`，文件 76 行 —— 宿主显式四态：Ready  Degraded  Empty  Failed。 *
- `ReadingGoalStats` data class，`core/host/readinggoal/ReadingGoalStats.kt:16`，文件 85 行 —— 阅读目标状态机只读累计统计：事件总数、被拒数、非法数、钳制数、日达成数、月达成数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个
- `ReadingGoalStatsRecorder` class，`core/host/readinggoal/ReadingGoalStats.kt:43`，文件 85 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
