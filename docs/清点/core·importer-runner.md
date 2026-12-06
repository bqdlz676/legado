# core / importer/runner 类清单（机检）

类 3 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ImportEngine` class，`core/importer/runner/ImportEngine.kt:20`，文件 74 行 —— 导入编排引擎：排队步进、状态流转、失败重试与超限终态裁决。 本类不碰文件、网络，也不做时钟睡眠；唯一外部动作走 [ImportRunner]
- `ImportReport` data class，`core/importer/runner/ImportReport.kt:14`，文件 41 行 —— 批次导入汇总报告：完成数、失败清单（任务 id, 原因）、跳过数。 @param done 完成数，取自进度快照。 @param faile
- `ImportRunner` interface，`core/importer/runner/ImportRunner.kt:14`，文件 25 行 —— 执行器端口：编排层唯一的外部动作出口。 为什么做成端口（接口注入）：本编排层只负责排队、状态流转、重试与汇总，不直接读文件、 不调解析器、不
