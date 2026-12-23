# core / backup/io 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `BackupEngine` class，`core/backup/io/BackupEngine.kt:15`，文件 77 行 —— 备份  恢复编排引擎：把计划逐条交给读写端口，单条失败不中断整轮，失败留痕可查。 引擎本身不持有任何存储实现：写与读分别经 [BackupW
- `BackupReader` interface，`core/backup/io/BackupReader.kt:9`，文件 19 行 —— 备份读端口：编排层唯一的外部读入口。 与 [BackupWriter] 成对存在：恢复时按顺序经本端口读回字节，再交编排层校验； 端口背后是
- `BackupReport` data class，`core/backup/io/BackupReport.kt:11`，文件 40 行 ⚠同名2处 —— 一轮备份  恢复的结果计数。 @param written 成功写入（或恢复）条数。 @param failed 失败条数。 @param 
- `BackupWriter` interface，`core/backup/io/BackupWriter.kt:10`，文件 21 行 —— 备份写端口：编排层唯一的外部写出口。 为什么读写走接口注入：编排规则（取舍、排序、校验、计数）必须纯 JVM、可脱离设备单测； 真正落盘、传
