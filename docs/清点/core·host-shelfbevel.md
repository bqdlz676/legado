# core / host/shelfbevel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbevelHost` class，`core/host/shelfbevel/ShelfbevelHost.kt:23`，文件 260 行 —— 书架斜边状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，斜边宽  斜角钳制、 视觉轻量折算与失衡判定收口在本类，接线侧只能发
- `BevelSpec` data class，`core/host/shelfbevel/ShelfbevelModel.kt:14`，文件 73 行 —— 斜边规格（不可变，外部只读）。 @property bevelWidthMm 斜边宽（毫米），钳到 [0, 30]（判据①）。 @prope
- `BevelState` data class，`core/host/shelfbevel/ShelfbevelModel.kt:26`，文件 73 行 —— 斜边状态快照（不可变，外部只读）。 @property spec 当前斜边规格；未设斜边时斜边宽恒 0、斜角恒下限 10（判据⑥ Empty
- `ShelfbevelEvent` sealed interface，`core/host/shelfbevel/ShelfbevelModel.kt:33`，文件 73 行 —— 事件封闭集合：书架斜边发动作，斜边宽  斜角规则收口在 [ShelfbevelHost]。 *
- `ShelfbevelMark` enum class，`core/host/shelfbevel/ShelfbevelModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  失衡  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfbevelStage` enum class，`core/host/shelfbevel/ShelfbevelModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  unbalanced） Empty（未设斜边） Failed。 *
- `ShelfbevelStats` data class，`core/host/shelfbevel/ShelfbevelStats.kt:12`，文件 36 行 —— 书架斜边统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
