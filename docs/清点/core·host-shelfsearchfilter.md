# core / host/shelfsearchfilter 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfSearchFilterHost` class，`core/host/shelfsearchfilter/ShelfSearchFilterHost.kt:24`，文件 157 行 —— 书架搜索过滤迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 先按进度档位粗筛：UNREAD 0  READING 1..99
- `FilterKind` enum class，`core/host/shelfsearchfilter/ShelfSearchFilterModel.kt:19`，文件 102 行 —— 过滤档位：全部  未读  在读  已完结  按作者。 *
- `FilterRow` data class，`core/host/shelfsearchfilter/ShelfSearchFilterModel.kt:36`，文件 102 行 —— 书架条目行（注意类名用 [FilterRow]，避免与既有 `ShelfRow` 同名冲突）。 @property id 条目标识。 @pr
- `FilterState` data class，`core/host/shelfsearchfilter/ShelfSearchFilterModel.kt:52`，文件 102 行 —— 过滤快照（不可变，外部只读）。 @property kind 当前档位。 @property keyword 归一化后的关键字；空串表示不按
- `FilterEvent` sealed interface，`core/host/shelfsearchfilter/ShelfSearchFilterModel.kt:71`，文件 102 行 —— 过滤事件封闭集合：迁移规则收口在 [ShelfSearchFilterHost]。 *
- `FilterStage` enum class，`core/host/shelfsearchfilter/ShelfSearchFilterModel.kt:87`，文件 102 行 —— 宿主显式状态：Ready  Degraded(有 normalized)  Empty(源数据为空)  Failed。 *
- `FilterMark` enum class，`core/host/shelfsearchfilter/ShelfSearchFilterModel.kt:95`，文件 102 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `ShelfSearchFilterStats` data class，`core/host/shelfsearchfilter/ShelfSearchFilterStats.kt:14`，文件 36 行 —— 书架搜索过滤统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事
