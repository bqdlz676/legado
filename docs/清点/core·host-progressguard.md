# core / host/progressguard 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ProgressGuardHost` class，`core/host/progressguard/ProgressGuardHost.kt:15`，文件 96 行 —— 阅读进度守卫状态机（纯 JVM，可单测；参考时钟由构造器 [nowMs] 注入，不读系统钟）。 判定口径（对应派单判据，按拦截优先级从上到下
- `ReadingProgress` data class，`core/host/progressguard/ProgressGuardModel.kt:17`，文件 53 行 —— 一条阅读进度记录。 @property bookId 书籍唯一标识；空白由 [ProgressGuardHost] 判 NoBook。 @p
- `GuardDecision` data class，`core/host/progressguard/ProgressGuardModel.kt:31`，文件 53 行 —— 守卫回执：是否接受 + 判定原因。 @property accept true 表示进度被采纳并落表；false 表示被拦，表内记录保持原样
- `GuardReason` enum class，`core/host/progressguard/ProgressGuardModel.kt:37`，文件 53 行 —— 守卫判定原因封闭集合。 *
- `GuardStatsSnapshot` data class，`core/host/progressguard/ProgressGuardStats.kt:11`，文件 70 行 —— 守卫计数只读快照（四桶冻结一帧，外部改不动内部累计）。 @property accepted 被采纳落表的判定数（含同位置幂等刷新）。 @p
- `ProgressGuardStats` class，`core/host/progressguard/ProgressGuardStats.kt:24`，文件 70 行 —— 守卫计数累加器（不可变值语义；[bump] 返回新实例，不就地改）。 为什么与判定分离：统计只做累计上报，不参与守卫迁移，避免「为了统计好看
