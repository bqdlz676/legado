# core / host/readingsprint 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingSprintResult` data class，`core/host/readingsprint/ReadingSprintHost.kt:45`，文件 235 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的冲刺快照 @param mark 判定标
- `ReadingSprintHost` class，`core/host/readingsprint/ReadingSprintHost.kt:64`，文件 235 行 —— 阅读冲刺状态机（纯 JVM，无渲染、无系统时钟）。 迁移口径（对应派单判据）： - 判据①：phase 只允许 IDLE  FOCUS  B
- `SprintGoal` data class，`core/host/readingsprint/ReadingSprintModel.kt:10`，文件 77 行 —— 阅读冲刺目标：总轮数、每轮专注分钟、轮间休息分钟。 @param rounds 专注轮数；入参越界由 Host 钳到 [1, 12] @pa
- `SprintState` data class，`core/host/readingsprint/ReadingSprintModel.kt:24`，文件 77 行 —— 阅读冲刺只读快照：当前目标、所处阶段、当前轮次、阶段内已耗毫秒。 @param goal 当前目标；null 表示尚未开始 @param p
- `ReadingSprintEvent` sealed interface，`core/host/readingsprint/ReadingSprintModel.kt:37`，文件 77 行 —— 阅读冲刺状态机输入事件封闭集合。 视觉层只把计时与操作翻译成这些事件；阶段推进全部收口在 [ReadingSprintHost]，外部不得就
- `ReadingSprintMark` enum class，`core/host/readingsprint/ReadingSprintModel.kt:60`，文件 77 行 —— 事件处置标记：OK 正常通过；REJECTED 被规则拦截；NOOP 事件被忽略；CLAMPED 字段被钳制；ADVANCED 阶段推进。 
- `ReadingSprintStage` enum class，`core/host/readingsprint/ReadingSprintModel.kt:70`，文件 77 行 —— 宿主显式四态：Ready  Degraded  Empty  Failed。 *
- `ReadingSprintStats` data class，`core/host/readingsprint/ReadingSprintStats.kt:15`，文件 77 行 —— 阅读冲刺状态机只读累计统计：事件总数、被拒数、忽略数、钳制数、阶段推进数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开
- `ReadingSprintStatsRecorder` class，`core/host/readingsprint/ReadingSprintStats.kt:40`，文件 77 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
