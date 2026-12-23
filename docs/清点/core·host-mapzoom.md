# core / host/mapzoom 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `MapZoomHost` class，`core/host/mapzoom/MapZoomHost.kt:23`，文件 246 行 —— 地图缩放状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 抬手吸附到档位集合 [1, 2, 3, 5, 8, 13,
- `ZoomState` data class，`core/host/mapzoom/MapZoomModel.kt:20`，文件 71 行 —— 缩放视图快照（不可变，外部只读）。 @property level 当前缩放级，合法域 [1, 20]。 @property focalX 
- `ZoomEvent` sealed interface，`core/host/mapzoom/MapZoomModel.kt:29`，文件 71 行 —— 事件封闭集合：手势侧发动作，迁移规则收口在 [MapZoomHost]。 *
- `ZoomMark` enum class，`core/host/mapzoom/MapZoomModel.kt:50`，文件 71 行 —— 本包内收口标记：常规接受  越界钳制  非法输入  结束吸附到档位。 *
- `ZoomStage` enum class，`core/host/mapzoom/MapZoomModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（焦点曾被视口边界钳回） Empty（未初始化） Failed（携带 reason）。 *
- `MapZoomStats` data class，`core/host/mapzoom/MapZoomStats.kt:12`，文件 36 行 —— 地图缩放统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
