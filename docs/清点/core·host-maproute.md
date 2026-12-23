# core / host/maproute 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `MapRouteResult` data class，`core/host/maproute/MapRouteHost.kt:27`，文件 166 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的路线快照 @param mark 判定标
- `MapRouteHost` class，`core/host/maproute/MapRouteHost.kt:44`，文件 166 行 —— 地图路线状态机（纯 JVM，无渲染、无系统时钟）。 迁移口径（对应派单判据）： - 判据①：坐标非归一化（任一分量 <0 或 >1）的点丢弃
- `Waypoint` data class，`core/host/maproute/MapRouteModel.kt:10`，文件 74 行 —— 路线航点（不可变值对象）。 @param id 航点唯一标识；同 id 重复点保留先到者 @param x 归一化横坐标，合法区间 [0, 
- `RouteState` data class，`core/host/maproute/MapRouteModel.kt:23`，文件 74 行 —— 地图路线只读快照：有效航点列表、当前游标、缩放级别。 @param points 已过滤越界坐标、已按 id 去重的航点；不足两点时为空表 
- `MapRouteEvent` sealed interface，`core/host/maproute/MapRouteModel.kt:35`，文件 74 行 —— 地图路线状态机输入事件封闭集合。 视觉层只把路线装载与游标操作翻译成这些事件；归一与判定全部收口在 [MapRouteHost]，外部不得就
- `MapRouteMark` enum class，`core/host/maproute/MapRouteModel.kt:55`，文件 74 行 —— 事件处置标记：OK 正常通过；REJECTED 被规则拦截；NOOP 游标不动；DROPPED 越界坐标；CLAMPED 缩放钳制；DEDU
- `MapRouteStage` enum class，`core/host/maproute/MapRouteModel.kt:67`，文件 74 行 —— 宿主显式四态：Ready  Degraded  Empty  Failed。 *
- `MapRouteStats` data class，`core/host/maproute/MapRouteStats.kt:18`，文件 96 行 —— 地图路线状态机只读累计统计：事件总数、被拒数、越界坐标数、重复 id 数、 缩放钳制数、游标忽略数、不足两点成线次数。 为什么独立于判定：统
- `MapRouteStatsRecorder` class，`core/host/maproute/MapRouteStats.kt:47`，文件 96 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
