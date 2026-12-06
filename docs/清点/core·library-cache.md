# core / library/cache 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 2 个。

- `CachePolicy` data class，`core/library/cache/CachePolicy.kt:14`，文件 39 行 —— 缓存准入策略：条目数  字节数  存活时长三条阈值，任一越界即不准入。 纯数值判定，不读时钟、不碰 IO；时间戳由接线层以 Long 传入，
- `CacheStats` data class，`core/library/cache/CacheStats.kt:13`，文件 44 行 ⚠同名2处 —— 缓存统计快照：命中、未命中、淘汰三项计数（monoid，可分片归并）。 代数口径与 [LibraryCounters] 一致：逐分量 Lon
- `LruCache` class，`core/library/cache/LruCache.kt:17`，文件 61 行 —— 固定容量 LRU 缓存（纯 JVM，自实现淘汰，不依赖第三方缓存库）。 为什么 LRU 自己实现：本规格只需要「最久未用先淘汰 + 命中未命
- `SchemaVersion` data class，`core/library/cache/VersionMigration.kt:9`，文件 36 行 ⚠同名2处 —— Schema 版本号：主版本 + 次版本，纯值对象。 @param major 主版本；主版本号变动即视为跨代 schema，需要迁移 @p
