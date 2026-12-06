# core / backup/plan 类清单（机检）

类 3 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `PlanBuilder` class，`core/backup/plan/PlanBuilder.kt:16`，文件 62 行 —— 备份计划构造器：逐条收集条目，去重、归类、排序后产出 [BackupPlan]。 为什么用可变构造器而不是一次性传列表：收集过程中条目来源分
- `RestoreVerdict` sealed interface，`core/backup/plan/RestoreValidator.kt:12`，文件 59 行 —— 恢复校验结论：完整可恢复，或部分可恢复（缺失项与损坏项分别列出）。 为什么分两类而不是一个失败清单：缺失是备份包里根本没有这份条目，损坏是条
- `SizeGuard` object，`core/backup/plan/SizeGuard.kt:18`，文件 69 行 —— 体积超限守卫：计划超出字节上限时，按类别优先级逐条丢弃，而不是让整份备份整体失败。 为什么按类别丢弃而不是整体失败：书本体、阅读进度、书签批
