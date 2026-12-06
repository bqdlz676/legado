# core / core/backup 类清单（机检）

类 13 个，跨文件 12 个，其中简单类名在他处另有同名 1 个。

- `BackupRestoreArbiter` object，`core/backup/BackupRestoreArbiter.kt:20`，文件 451 行 —— 备份「恢复前校验与版本兼容裁决」纯 JVM 内核件（零平台依赖）。 为什么归 core：旧版备份包拿回后，格式版本低了怎么逐级升、缺字段怎么
- `BackupSegmenter` object，`core/backup/BackupSegmenter.kt:20`，文件 392 行 —— 备份分段与校验器（纯规则内核，零平台依赖）。 为什么归 core：一库数据（书  章节  书签  批注  进度）打包备份时「怎么按字节上限切
- `BackupEngine` class，`core/backup/io/BackupEngine.kt:15`，文件 77 行 —— 备份  恢复编排引擎：把计划逐条交给读写端口，单条失败不中断整轮，失败留痕可查。 引擎本身不持有任何存储实现：写与读分别经 [BackupW
- `BackupReader` interface，`core/backup/io/BackupReader.kt:9`，文件 19 行 —— 备份读端口：编排层唯一的外部读入口。 与 [BackupWriter] 成对存在：恢复时按顺序经本端口读回字节，再交编排层校验； 端口背后是
- `BackupReport` data class，`core/backup/io/BackupReport.kt:11`，文件 40 行 ⚠同名2处 —— 一轮备份  恢复的结果计数。 @param written 成功写入（或恢复）条数。 @param failed 失败条数。 @param 
- `BackupWriter` interface，`core/backup/io/BackupWriter.kt:10`，文件 21 行 —— 备份写端口：编排层唯一的外部写出口。 为什么读写走接口注入：编排规则（取舍、排序、校验、计数）必须纯 JVM、可脱离设备单测； 真正落盘、传
- `BackupCategory` enum class，`core/backup/model/BackupEntry.kt:9`，文件 81 行 —— 备份条目类别（编排层据此决定丢弃优先级与恢复顺序）。 为什么枚举化：类别要参与超限丢弃与恢复排序两条规则；用枚举而非裸字符串，类别拼错在 编
- `BackupEntry` data class，`core/backup/model/BackupEntry.kt:75`，文件 81 行 —— 单条备份条目（不可变纯数据；编排层只读它，不就地改字段）。 @param path 条目回源路径，同一份备份内唯一；丢弃  恢复  校验都按
- `BackupManifest` data class，`core/backup/model/BackupManifest.kt:14`，文件 28 行 —— 备份清单：一份备份包的元信息与全部条目，是恢复校验与恢复排序的期望基线。 为什么清单与条目分离：条目列表可能很长，清单头（版本、生成时间、应
- `BackupPlan` data class，`core/backup/model/BackupPlan.kt:10`，文件 32 行 —— 一次备份的执行计划：待写条目列表 + 两个编排开关。 @param entries 计划内条目；构造方已按路径去重、排序，本结构不再二次整理
- `PlanBuilder` class，`core/backup/plan/PlanBuilder.kt:16`，文件 62 行 —— 备份计划构造器：逐条收集条目，去重、归类、排序后产出 [BackupPlan]。 为什么用可变构造器而不是一次性传列表：收集过程中条目来源分
- `RestoreVerdict` sealed interface，`core/backup/plan/RestoreValidator.kt:12`，文件 59 行 —— 恢复校验结论：完整可恢复，或部分可恢复（缺失项与损坏项分别列出）。 为什么分两类而不是一个失败清单：缺失是备份包里根本没有这份条目，损坏是条
- `SizeGuard` object，`core/backup/plan/SizeGuard.kt:18`，文件 69 行 —— 体积超限守卫：计划超出字节上限时，按类别优先级逐条丢弃，而不是让整份备份整体失败。 为什么按类别丢弃而不是整体失败：书本体、阅读进度、书签批
