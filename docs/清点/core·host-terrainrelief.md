# core / host/terrainrelief 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `TerrainReliefHost` class，`core/host/terrainrelief/TerrainReliefHost.kt:24`，文件 281 行 —— 地形隆起状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① baseDp 钳到 [0, 80]、amplitudeDp
- `ReliefSpec` data class，`core/host/terrainrelief/TerrainReliefModel.kt:20`，文件 86 行 ⚠同名2处 —— 地形隆起规格（不可变，外部只读）。 @property baseDp 基底起伏高度（dp），合法域 [0, 80]。 @property a
- `ReliefState` data class，`core/host/terrainrelief/TerrainReliefModel.kt:34`，文件 86 行 ⚠同名2处 —— 地形视图快照（不可变）。 @property spec 生效地形规格。 @property cameraTiltDeg 相机倾角（度），合法
- `ReliefEvent` sealed interface，`core/host/terrainrelief/TerrainReliefModel.kt:41`，文件 86 行 —— 事件封闭集合：壳层发动作，迁移规则收口在 [TerrainReliefHost]。 *
- `ReliefMark` enum class，`core/host/terrainrelief/TerrainReliefModel.kt:56`，文件 86 行 —— 本包内收口标记：常规接受  被拒  非法输入  越界钳制  方位角归一  倾角降层  顶点封顶。 *
- `ReliefStage` enum class，`core/host/terrainrelief/TerrainReliefModel.kt:80`，文件 86 行 —— 宿主四态：Ready  Degraded（有 clamped  autoDown  capped） Empty（未布局） Failed（携带
- `TerrainReliefStats` data class，`core/host/terrainrelief/TerrainReliefStats.kt:13`，文件 41 行 —— 地形隆起统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
