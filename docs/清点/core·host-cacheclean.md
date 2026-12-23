# core / host/cacheclean 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `CacheCleanHost` class，`core/host/cacheclean/CacheCleanHost.kt:22`，文件 210 行 —— 缓存清理状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：保护类目即使被点选也不清，计 skippedProte
- `CleanPhase` enum class，`core/host/cacheclean/CacheCleanModel.kt:6`，文件 110 行 —— 清理流程阶段：空闲  扫描中  清理中  完成  失败。
- `CacheItem` data class，`core/host/cacheclean/CacheCleanModel.kt:30`，文件 110 行 —— 单条缓存条目。 @property category 类目名（与点选集合同名匹配）。 @property sizeBytes 占用字节数。 
- `CleanState` data class，`core/host/cacheclean/CacheCleanModel.kt:44`，文件 110 行 —— 清理快照（不可变，外部只读）。 @property phase 当前流程阶段。 @property items 扫描拿到的条目清单（件内复制
- `CacheCleanEvent` sealed interface，`core/host/cacheclean/CacheCleanModel.kt:55`，文件 110 行 —— 清理事件封闭集合：视觉侧只负责把扫描结果  点选  进度回报翻译成事件， 迁移规则收口在 [CacheCleanHost]。
- `CleanMark` enum class，`core/host/cacheclean/CacheCleanModel.kt:74`，文件 110 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `CleanStage` enum class，`core/host/cacheclean/CacheCleanModel.kt:104`，文件 110 行 —— 宿主显式状态： - [Ready] 常规； - [Degraded] 出现过保护跳过或字节钳制； - [Empty] 无可清条目； - [F
- `CacheCleanStats` data class，`core/host/cacheclean/CacheCleanStats.kt:15`，文件 39 行 —— 缓存清理统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
