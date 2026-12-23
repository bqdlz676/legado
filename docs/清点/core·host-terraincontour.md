# core / host/terraincontour 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `TerrainContourHost` class，`core/host/terraincontour/TerrainContourHost.kt:21`，文件 161 行 —— 地形等高线层级迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 层级按 elevation 升序重排；重复海拔只留首个，丢弃条
- `ContourLevel` data class，`core/host/terraincontour/TerrainContourModel.kt:17`，文件 71 行 —— 等高线层级。 @property elevation 海拔高度；同层按此升序排列，浮点比较带 [EPS] 容差。 @property vis
- `ContourState` data class，`core/host/terraincontour/TerrainContourModel.kt:29`，文件 71 行 —— 等高线状态快照（不可变）。 @property levels 已排序去重后的层级表。 @property density 线条密度，恒 ∈ 
- `ContourEvent` sealed interface，`core/host/terraincontour/TerrainContourModel.kt:35`，文件 71 行 —— 事件封闭集合：动作只经此进入 Host。 *
- `ContourMark` enum class，`core/host/terraincontour/TerrainContourModel.kt:50`，文件 71 行 —— 事件处置标记。 *
- `ContourStage` enum class，`core/host/terraincontour/TerrainContourModel.kt:65`，文件 71 行 —— 宿主显式状态：Ready  Degraded（发生过钳制或无效匹配） Empty（零层级） Failed（不可解释的坏状态）。 *
- `TerrainContourStats` data class，`core/host/terraincontour/TerrainContourStats.kt:14`，文件 38 行 —— 等高线统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - rejecte
