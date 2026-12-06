# core / core/importer 类清单（机检）

类 14 个，跨文件 13 个，其中简单类名在他处另有同名 2 个。

- `ChapterSplitRules` object，`core/importer/ChapterSplitRules.kt:19`，文件 311 行 —— 导入切章规则内核（纯规则，零平台依赖）。 为什么归 core：纯文本全书导入时「哪些行是章节标题、在哪一行切开」是纯字符串与 拓扑判定，不碰
- `ImportChunkPlanner` object，`core/importer/ImportChunkPlanner.kt:18`，文件 437 行 —— 书籍导入「分块推进与失败续跑裁决」纯规则内核（零平台依赖）。 为什么归 core：切块、已完成  失败分流、本次调度序列、双口径进度、中断续
- `ImportFormat` enum class，`core/importer/model/ImportFormat.kt:10`，文件 69 行 —— 可识别的书籍格式枚举。 为什么枚举化：格式是后续解析  排版引擎分派的键；字符串裸传会让接线层把 `textplain` 与 `.txt` 
- `ImportProgress` data class，`core/importer/model/ImportProgress.kt:14`，文件 26 行 —— 导入进度四计数：总量、完成、失败、跳过。 计数口径互斥：一条任务在任一时刻只落入 Done  Failed  Skipped 之一，Pend
- `ImportSource` data class，`core/importer/model/ImportSource.kt:15`，文件 21 行 —— 待导入的外部来源描述（只读值对象）。 为什么是值对象：本编排层不直接碰文件系统，只搬运「从哪来、叫什么、多大、什么类型」 的元数据；真实读取
- `TaskState` sealed interface，`core/importer/model/ImportTask.kt:10`，文件 46 行 —— 导入任务状态机：`Pending → Running → Done  Failed  Skipped`。 为什么 sealed interf
- `ImportTask` data class，`core/importer/model/ImportTask.kt:38`，文件 46 行 ⚠同名2处 —— 一条导入任务的完整快照（不可变值对象；队列内部以副本落状态，不就地改写）。 @param id 确定性任务标识（按序号生成，不依赖随机  时
- `Deduplicator` class，`core/importer/queue/Deduplicator.kt:12`，文件 32 行 —— 同名同大小判重器。 为什么判重要看大小：同名文件可能是不同版本——修订版、截断重导、重新保存，内容已经 变化；若只看名字就挡掉，新版本永远进
- `ImportStats` data class，`core/importer/queue/ImportStats.kt:15`，文件 49 行 ⚠同名2处 —— 导入计数统计（可相加的计数 monoid）。 结合律：`(a merge b) merge c` 与 `a merge (b merge c
- `RetryPolicy` data class，`core/importer/queue/RetryPolicy.kt:13`，文件 29 行 —— 重试策略：最大尝试次数 + 阶梯退避时长表。 为什么重试要退避：瞬时故障（文件锁占用、IO 抖动、远端限流）往往需要一点时间自愈； 立刻重打
- `TaskQueue` class，`core/importer/queue/TaskQueue.kt:14`，文件 82 行 —— 导入任务队列：入队、出队、状态落账与进度计数的纯内存裁决结构。 为什么纯内存：队列只维护任务快照与流转规则，不读文件、不睡眠、不发起外部动作
- `ImportEngine` class，`core/importer/runner/ImportEngine.kt:20`，文件 74 行 —— 导入编排引擎：排队步进、状态流转、失败重试与超限终态裁决。 本类不碰文件、网络，也不做时钟睡眠；唯一外部动作走 [ImportRunner]
- `ImportReport` data class，`core/importer/runner/ImportReport.kt:14`，文件 41 行 —— 批次导入汇总报告：完成数、失败清单（任务 id, 原因）、跳过数。 @param done 完成数，取自进度快照。 @param faile
- `ImportRunner` interface，`core/importer/runner/ImportRunner.kt:14`，文件 25 行 —— 执行器端口：编排层唯一的外部动作出口。 为什么做成端口（接口注入）：本编排层只负责排队、状态流转、重试与汇总，不直接读文件、 不调解析器、不
