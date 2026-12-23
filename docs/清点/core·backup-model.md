# core / backup/model 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BackupCategory` enum class，`core/backup/model/BackupEntry.kt:9`，文件 81 行 —— 备份条目类别（编排层据此决定丢弃优先级与恢复顺序）。 为什么枚举化：类别要参与超限丢弃与恢复排序两条规则；用枚举而非裸字符串，类别拼错在 编
- `BackupEntry` data class，`core/backup/model/BackupEntry.kt:75`，文件 81 行 —— 单条备份条目（不可变纯数据；编排层只读它，不就地改字段）。 @param path 条目回源路径，同一份备份内唯一；丢弃  恢复  校验都按
- `BackupManifest` data class，`core/backup/model/BackupManifest.kt:14`，文件 28 行 —— 备份清单：一份备份包的元信息与全部条目，是恢复校验与恢复排序的期望基线。 为什么清单与条目分离：条目列表可能很长，清单头（版本、生成时间、应
- `BackupPlan` data class，`core/backup/model/BackupPlan.kt:10`，文件 32 行 —— 一次备份的执行计划：待写条目列表 + 两个编排开关。 @param entries 计划内条目；构造方已按路径去重、排序，本结构不再二次整理
