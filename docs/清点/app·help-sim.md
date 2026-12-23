# app / help/sim 类清单（机检）

类 33 个，跨文件 7 个，其中简单类名在他处另有同名 6 个。

- `CombatResolver` object，`help/sim/CombatResolver.kt:16`，文件 91 行 ⚠同名2处 —— 落文 · 遭遇战斗结算（core:sim  §五，兰彻斯特平方律简化） 攻方战力 = strength × (伏击 ×2) × (骑打步 ×
- `FiredEvent` data class，`help/sim/EventTrigger.kt:31`，文件 212 行 —— 落文 · 战役事件触发器（core:sim  §五） 事件完全由 campaign JSON 驱动：turn  部队 + 兵力阈值  士气状
- `EventTrigger` object，`help/sim/EventTrigger.kt:33`，文件 212 行
- `ResolvedIntent` data class，`help/sim/IntentResolver.kt:18`，文件 226 行 —— 落文 · 意图裁决器（core:sim  §五，15 条规则 + 渡河  续行） 优先级（契约 §五）： FIGHT > ROUT > BR
- `IntentContext` interface，`help/sim/IntentResolver.kt:25`，文件 226 行 —— 裁决所需的引擎上下文，由 SimEngine 实现，避免解析器反向依赖运行态细节。 *
- `IntentResolver` object，`help/sim/IntentResolver.kt:37`，文件 226 行 ⚠同名2处
- `Morale` enum class，`help/sim/MoraleSystem.kt:9`，文件 55 行 ⚠同名3处 —— 落文 · 士气  疲劳  补给系统（core:sim  §五） 士气阶梯：high → steady → wavering → broken
- `MoraleSystem` object，`help/sim/MoraleSystem.kt:25`，文件 55 行 ⚠同名2处
- `Pathfinder` object，`help/sim/Pathfinder.kt:13`，文件 191 行 ⚠同名2处 —— 落文 · 寻路器（core:sim  §六） A* 代价（契约 §五）：step = 距离 × (1 + slope45) × 路况系数。 
- `FocusSpec` data class，`help/sim/SimEngine.kt:23`，文件 522 行
- `RiverSpec` data class，`help/sim/SimEngine.kt:25`，文件 522 行
- `RidgeSpec` data class，`help/sim/SimEngine.kt:33`，文件 522 行
- `TerrainSpec` data class，`help/sim/SimEngine.kt:42`，文件 522 行
- `SideSpec` data class，`help/sim/SimEngine.kt:54`，文件 522 行
- `DiplomacySpec` data class，`help/sim/SimEngine.kt:56`，文件 522 行
- `ArmySpec` data class，`help/sim/SimEngine.kt:58`，文件 522 行
- `TriggerSpec` data class，`help/sim/SimEngine.kt:72`，文件 522 行
- `EventSpec` data class，`help/sim/SimEngine.kt:79`，文件 522 行
- `VictorySpec` data class，`help/sim/SimEngine.kt:91`，文件 522 行
- `CampaignSpec` data class，`help/sim/SimEngine.kt:99`，文件 522 行
- `LastKnown` data class，`help/sim/SimEngine.kt:119`，文件 522 行 —— 最后已知位置：fuzzy>0 表示视野外漂移后的模糊定位。 *
- `SimArmy` class，`help/sim/SimEngine.kt:121`，文件 522 行
- `MoveRecord` data class，`help/sim/SimEngine.kt:149`，文件 522 行
- `Highlight` data class，`help/sim/SimEngine.kt:160`，文件 522 行
- `VictoryResult` data class，`help/sim/SimEngine.kt:162`，文件 522 行
- `TurnResult` data class，`help/sim/SimEngine.kt:164`，文件 522 行
- `SimEngine` class，`help/sim/SimEngine.kt:176`，文件 522 行
- `Cell` data class，`help/sim/TerrainAnalyzer.kt:27`，文件 367 行 ⚠同名3处 —— 网格坐标（r 行向下，c 列向右）。 *
- `BBox` data class，`help/sim/TerrainAnalyzer.kt:30`，文件 367 行 —— 经纬度包围盒。 *
- `HighGround` data class，`help/sim/TerrainAnalyzer.kt:38`，文件 367 行 —— 制高点记录：相对邻域高差越大，advantage 越高（封顶 1.6）。 *
- `PassPoint` data class，`help/sim/TerrainAnalyzer.kt:41`，文件 367 行 —— 渡口  关隘记录。 *
- `TerrainData` class，`help/sim/TerrainAnalyzer.kt:44`，文件 367 行 —— 分析后的只读地形网格。 *
- `TerrainAnalyzer` object，`help/sim/TerrainAnalyzer.kt:124`，文件 367 行
