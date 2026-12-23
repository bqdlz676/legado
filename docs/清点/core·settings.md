# core / settings 类清单（机检）

类 3 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `SettingDependencyResolver` object，`core/settings/SettingDependencyResolver.kt:22`，文件 396 行 —— 设置项依赖联动裁决器（纯 JVM，零平台依赖）。 为什么存在：设置页里「某档位开了才允许开某项」「同组只能选一项」这类联动规则， 属于不依赖
- `SettingsMigrationArbiter` object，`core/settings/SettingsMigrationArbiter.kt:22`，文件 407 行 —— 设置「版本迁移与默认值回填裁决」纯 JVM 内核件（零平台依赖）。 为什么存在：旧版设置快照升级到目标版本后，老键名怎么映射到新键、弃用键怎
- `SettingsSearchIndex` object，`core/settings/SettingsSearchIndex.kt:25`，文件 450 行 —— 设置项搜索与结果排序索引（纯 JVM 内核，零平台依赖）。 为什么存在：设置页需要在一批设置项里按关键词「查得到、排得准、空查询有兜底」。 
