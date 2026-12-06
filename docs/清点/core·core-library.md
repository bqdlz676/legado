# core / core/library 类清单（机检）

类 10 个，跨文件 9 个，其中简单类名在他处另有同名 3 个。

- `CachePolicy` data class，`core/library/cache/CachePolicy.kt:14`，文件 39 行 —— 缓存准入策略：条目数  字节数  存活时长三条阈值，任一越界即不准入。 纯数值判定，不读时钟、不碰 IO；时间戳由接线层以 Long 传入，
- `CacheStats` data class，`core/library/cache/CacheStats.kt:13`，文件 44 行 ⚠同名2处 —— 缓存统计快照：命中、未命中、淘汰三项计数（monoid，可分片归并）。 代数口径与 [LibraryCounters] 一致：逐分量 Lon
- `LruCache` class，`core/library/cache/LruCache.kt:17`，文件 61 行 —— 固定容量 LRU 缓存（纯 JVM，自实现淘汰，不依赖第三方缓存库）。 为什么 LRU 自己实现：本规格只需要「最久未用先淘汰 + 命中未命
- `SchemaVersion` data class，`core/library/cache/VersionMigration.kt:9`，文件 36 行 ⚠同名2处 —— Schema 版本号：主版本 + 次版本，纯值对象。 @param major 主版本；主版本号变动即视为跨代 schema，需要迁移 @p
- `BookMeta` data class，`core/library/model/BookMeta.kt:19`，文件 68 行 ⚠同名2处 —— 书籍在书库层的静态元数据快照（纯 JVM 值对象，零平台依赖）。 为什么不做 JSON 解析：本件只承担「字段映射 + 边界校验」，不承担任
- `BookStatus` enum class，`core/library/model/BookMeta.kt:55`，文件 68 行 —— 书籍连载状态。枚举封闭，不依赖外部字符串映射；未知一律落 [Unknown]。
- `BookSourceRef` data class，`core/library/model/BookSourceRef.kt:15`，文件 37 行 —— 书源引用快照（纯 JVM 值对象，零平台依赖）。 为什么只是 Ref：本件只保存「书源身份 + 可用性 + 排序权重」的引用信息， 不携带采
- `ChapterMeta` data class，`core/library/model/ChapterMeta.kt:13`，文件 37 行 —— 章节元数据快照（纯 JVM 值对象，零平台依赖）。 与 [BookMeta] 同口径：只做字段映射，不解析列表串、不抓取章节正文、不读磁盘。
- `LibraryCounters` data class，`core/library/model/LibraryCounters.kt:19`，文件 57 行 —— 书库计数单体（monoid）：书籍数  章节数  字数三个分量的纯数值累加。 代数口径（供分片汇总与离线对账复用）： - **结合律**：`
- `SourceVerdict` sealed interface，`core/library/validate/SourceValidator.kt:11`，文件 63 行 —— 书源校验封闭结论：通过  驳回（带逐条理由）。 为什么不用抛异常表达驳回：校验是「批量过清单」场景，一条坏源不应中断整批； 结论落成 sea
