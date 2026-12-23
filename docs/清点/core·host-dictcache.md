# core / host/dictcache 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `DictCacheHost` class，`core/host/dictcache/DictCacheHost.kt:21`，文件 183 行 —— 词典缓存 LRU 状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：[DictCacheEvent.Get] 命
- `DictCacheEntry` data class，`core/host/dictcache/DictCacheModel.kt:16`，文件 79 行 —— 词典缓存条目（不可变）。 @property word 词条键；同词重复 [DictCacheEvent.Put] 覆盖 payload，不
- `CacheState` data class，`core/host/dictcache/DictCacheModel.kt:31`，文件 79 行 —— 缓存快照（不可变，外部只读）。 @property entries 当前条目列表；恒满足 size ≤ capacity。 @propert
- `DictCacheEvent` sealed interface，`core/host/dictcache/DictCacheModel.kt:39`，文件 79 行 —— 事件封闭集合：壳层发动作，迁移规则收口在 [DictCacheHost]。 *
- `DictCacheMark` enum class，`core/host/dictcache/DictCacheModel.kt:57`，文件 79 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `DictCacheStage` enum class，`core/host/dictcache/DictCacheModel.kt:73`，文件 79 行 —— 宿主显式状态。 - [Ready] 常规； - [Degraded] 有非法容量入参； - [Empty] 空缓存； - [Failed] 
- `DictCacheStats` data class，`core/host/dictcache/DictCacheStats.kt:11`，文件 39 行 —— 词典缓存统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 空缓存上手动逐出； 非法数 = 容
