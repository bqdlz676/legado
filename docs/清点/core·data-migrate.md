# core / data/migrate 类清单（机检）

类 10 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `MigrationStep` data class，`core/data/migrate/CompatVerdict.kt:9`，文件 52 行 —— 一条迁移链步骤：[from] 版本 → [to] 版本；链内相邻步骤首尾相接，次序由注册表装配保证。 为什么链步骤独立成数据类：判定层（[S
- `CompatVerdict` sealed interface，`core/data/migrate/CompatVerdict.kt:23`，文件 52 行 —— 兼容判定封闭结论：四态互斥，消费方一眼看出当前内核能不能读这份数据。 口径： - [Compatible] 数据 schema 不高于内核，
- `DroppedField` data class，`core/data/migrate/MigrateReport.kt:9`，文件 55 行 —— 一条被丢弃的旧字段：字段名 + 丢弃原因。 为什么丢弃必须带名：跨版本迁移最危险的故障是"静默少列"——旧键被悄悄扔掉，下游按新口径 读到缺
- `StepReport` data class，`core/data/migrate/MigrateReport.kt:20`，文件 55 行 —— 单步迁移留痕：从哪个版本到哪个版本、补了哪些字段、丢了哪些字段。 @param patched 本步补默认值的字段名（缺域计数一类回填，值由
- `MigrateReport` data class，`core/data/migrate/MigrateReport.kt:40`，文件 55 行 —— 一轮迁移执行结果：应用了哪几步、哪些字段被补、哪些被丢，全量留痕给日志与体检页。 为什么与判定结论分开：[CompatVerdict] 回答
- `MigrationOutcome` data class，`core/data/migrate/Migrators.kt:9`，文件 154 行 —— 一步迁移的产出：迁移后的清单视图 + 本步补的字段 + 本步丢的字段。 为什么不直接返 Map：只返 Map 就补了什么、丢了什么都留不下痕
- `MigrationEntry` data class，`core/data/migrate/Migrators.kt:26`，文件 154 行 —— 注册表一条版本边：[from] 版本经 [fn] 升到 [to] 版本；[label] 进报告留痕。
- `Migrators` class，`core/data/migrate/Migrators.kt:39`，文件 154 行 —— 迁移注册表与执行器：按 `from→to` 登记纯函数迁移，装配可达链并逐步落地。 为什么注册表可注入：判定闸默认走内置 [DEFAULT]
- `SchemaGate` class，`core/data/migrate/SchemaGate.kt:16`，文件 64 行 —— 装配兼容闸：本机内核版本、数据清单 schema、包最低内核要求三方对齐，给出可读与否的封闭结论。 为什么放在 coredatamigrat
- `SchemaVersion` class，`core/data/migrate/SchemaVersion.kt:14`，文件 103 行 ⚠同名2处
