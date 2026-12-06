# core / importer/queue 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `Deduplicator` class，`core/importer/queue/Deduplicator.kt:12`，文件 32 行 —— 同名同大小判重器。 为什么判重要看大小：同名文件可能是不同版本——修订版、截断重导、重新保存，内容已经 变化；若只看名字就挡掉，新版本永远进
- `ImportStats` data class，`core/importer/queue/ImportStats.kt:15`，文件 49 行 ⚠同名2处 —— 导入计数统计（可相加的计数 monoid）。 结合律：`(a merge b) merge c` 与 `a merge (b merge c
- `RetryPolicy` data class，`core/importer/queue/RetryPolicy.kt:13`，文件 29 行 —— 重试策略：最大尝试次数 + 阶梯退避时长表。 为什么重试要退避：瞬时故障（文件锁占用、IO 抖动、远端限流）往往需要一点时间自愈； 立刻重打
- `TaskQueue` class，`core/importer/queue/TaskQueue.kt:14`，文件 82 行 —— 导入任务队列：入队、出队、状态落账与进度计数的纯内存裁决结构。 为什么纯内存：队列只维护任务快照与流转规则，不读文件、不睡眠、不发起外部动作
