# core / importer/model 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `ImportFormat` enum class，`core/importer/model/ImportFormat.kt:10`，文件 69 行 —— 可识别的书籍格式枚举。 为什么枚举化：格式是后续解析  排版引擎分派的键；字符串裸传会让接线层把 `textplain` 与 `.txt` 
- `ImportProgress` data class，`core/importer/model/ImportProgress.kt:14`，文件 26 行 —— 导入进度四计数：总量、完成、失败、跳过。 计数口径互斥：一条任务在任一时刻只落入 Done  Failed  Skipped 之一，Pend
- `ImportSource` data class，`core/importer/model/ImportSource.kt:15`，文件 21 行 —— 待导入的外部来源描述（只读值对象）。 为什么是值对象：本编排层不直接碰文件系统，只搬运「从哪来、叫什么、多大、什么类型」 的元数据；真实读取
- `TaskState` sealed interface，`core/importer/model/ImportTask.kt:10`，文件 46 行 —— 导入任务状态机：`Pending → Running → Done  Failed  Skipped`。 为什么 sealed interf
- `ImportTask` data class，`core/importer/model/ImportTask.kt:38`，文件 46 行 ⚠同名2处 —— 一条导入任务的完整快照（不可变值对象；队列内部以副本落状态，不就地改写）。 @param id 确定性任务标识（按序号生成，不依赖随机  时
