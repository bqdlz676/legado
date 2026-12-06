# core / host/mapbanner 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `MapBannerHost` class，`core/host/mapbanner/MapBannerHost.kt:23`，文件 239 行 —— 地图旗标状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① zoom < 0.8 时只显示 priority ≥2 的
- `Banner` data class，`core/host/mapbanner/MapBannerModel.kt:20`，文件 81 行 —— 地图旗标快照（不可变，外部只读）。 @property id 旗标唯一标识，聚焦与覆盖比对都按它走。 @property title 旗标题
- `BannerState` data class，`core/host/mapbanner/MapBannerModel.kt:35`，文件 81 行 —— 旗标墙状态快照（不可变，外部只读）。 @property banners 当前全量旗标。 @property zoom 当前缩放级别，钳到 
- `MapBannerEvent` sealed interface，`core/host/mapbanner/MapBannerModel.kt:42`，文件 81 行 —— 事件封闭集合：数据就绪、缩放调整、聚焦、复位；迁移规则收口在 [MapBannerHost]。 *
- `BannerMark` enum class，`core/host/mapbanner/MapBannerModel.kt:57`，文件 81 行 —— 处置标记：常规接受  低倍过滤  越界钳制  同 id 覆盖  拒入。 *
- `BannerStage` enum class，`core/host/mapbanner/MapBannerModel.kt:75`，文件 81 行 —— 宿主四态：Ready  Degraded(有 filteredclampedoverwrite)  Empty(无旗标)  Failed(携
- `MapBannerStats` data class，`core/host/mapbanner/MapBannerStats.kt:11`，文件 35 行 —— 地图旗标统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
