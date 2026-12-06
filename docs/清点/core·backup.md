# core / backup 类清单（机检）

类 2 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `BackupRestoreArbiter` object，`core/backup/BackupRestoreArbiter.kt:20`，文件 451 行 —— 备份「恢复前校验与版本兼容裁决」纯 JVM 内核件（零平台依赖）。 为什么归 core：旧版备份包拿回后，格式版本低了怎么逐级升、缺字段怎么
- `BackupSegmenter` object，`core/backup/BackupSegmenter.kt:20`，文件 392 行 —— 备份分段与校验器（纯规则内核，零平台依赖）。 为什么归 core：一库数据（书  章节  书签  批注  进度）打包备份时「怎么按字节上限切
