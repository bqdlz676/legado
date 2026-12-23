# core / host/goldleaf 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `GoldleafHost` class，`core/host/goldleaf/GoldleafHost.kt:26`，文件 222 行 —— 金箔贴面状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① region 只允许 标题  边框  纹章，其他回落 标题
- `LeafPatch` data class，`core/host/goldleaf/GoldleafModel.kt:18`，文件 76 行 —— 单片金箔贴面（不可变，外部只读）。 @property region 贴面区域名，只允许 标题  边框  纹章，其他回落 标题（判据①）。 
- `GoldleafState` data class，`core/host/goldleaf/GoldleafModel.kt:30`，文件 76 行 —— 金箔状态快照（不可变，外部只读）。 @property patches 归一化之后的箔片清单。 @property lightAngle 入
- `GoldleafEvent` sealed interface，`core/host/goldleaf/GoldleafModel.kt:37`，文件 76 行 —— 事件封闭集合：箔片数据就绪  设光照角度  复位；迁移规则收口在 [GoldleafHost]。 *
- `GoldleafMark` enum class，`core/host/goldleaf/GoldleafModel.kt:49`，文件 76 行 —— 处置标记：常规接受  非法区域  损耗钳制  角度回绕  无箔片  拒入。 *
- `GoldleafStage` enum class，`core/host/goldleaf/GoldleafModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded(有 invalidclampedwrapped)  Empty(无箔片)  Failed(携带 r
- `GoldleafStats` data class，`core/host/goldleaf/GoldleafStats.kt:12`，文件 38 行 —— 金箔贴面统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
