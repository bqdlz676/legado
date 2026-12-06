# core / host/inkwashsky 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkwashedSkyHost` class，`core/host/inkwashsky/InkwashedSkyHost.kt:23`，文件 223 行 —— 水墨天幕状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① depth 重复的层保留最先出现者计 deduped。 -
- `SkyLayer` data class，`core/host/inkwashsky/InkwashedSkyModel.kt:17`，文件 67 行 —— 单层天幕（不可变，外部只读）。 @property depth 层深序号；重复 depth 保留最先出现者（判据①）。 @property 
- `SkyState` data class，`core/host/inkwashsky/InkwashedSkyModel.kt:30`，文件 67 行 —— 天幕状态快照（不可变，外部只读）。 @property layers 去重归一后的天幕层。 @property phaseMs 动画相位毫秒
- `InkwashedSkyEvent` sealed interface，`core/host/inkwashsky/InkwashedSkyModel.kt:37`，文件 67 行 —— 事件封闭集合：天幕侧发动作，归一与相位规则收口在 [InkwashedSkyHost]。 *
- `InkwashedSkyMark` enum class，`core/host/inkwashsky/InkwashedSkyModel.kt:52`，文件 67 行 —— 本包内收口标记：常规接受  深度去重  数值钳制  空态拒入  空层仍推进。 *
- `InkwashedSkyStage` enum class，`core/host/inkwashsky/InkwashedSkyModel.kt:61`，文件 67 行 —— 宿主四态：Ready  Degraded（有 deduped  clamped  rejected） Empty（无层） Failed。 *
- `InkwashedSkyStats` data class，`core/host/inkwashsky/InkwashedSkyStats.kt:11`，文件 35 行 —— 水墨天幕统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
