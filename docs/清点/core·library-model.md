# core / library/model 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `BookMeta` data class，`core/library/model/BookMeta.kt:19`，文件 68 行 ⚠同名2处 —— 书籍在书库层的静态元数据快照（纯 JVM 值对象，零平台依赖）。 为什么不做 JSON 解析：本件只承担「字段映射 + 边界校验」，不承担任
- `BookStatus` enum class，`core/library/model/BookMeta.kt:55`，文件 68 行 —— 书籍连载状态。枚举封闭，不依赖外部字符串映射；未知一律落 [Unknown]。
- `BookSourceRef` data class，`core/library/model/BookSourceRef.kt:15`，文件 37 行 —— 书源引用快照（纯 JVM 值对象，零平台依赖）。 为什么只是 Ref：本件只保存「书源身份 + 可用性 + 排序权重」的引用信息， 不携带采
- `ChapterMeta` data class，`core/library/model/ChapterMeta.kt:13`，文件 37 行 —— 章节元数据快照（纯 JVM 值对象，零平台依赖）。 与 [BookMeta] 同口径：只做字段映射，不解析列表串、不抓取章节正文、不读磁盘。
- `LibraryCounters` data class，`core/library/model/LibraryCounters.kt:19`，文件 57 行 —— 书库计数单体（monoid）：书籍数  章节数  字数三个分量的纯数值累加。 代数口径（供分片汇总与离线对账复用）： - **结合律**：`
