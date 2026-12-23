# core / host/inkdragonblood 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkdragonbloodHost` class，`core/host/inkdragonblood/InkdragonbloodHost.kt:23`，文件 255 行 —— 龙血竭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度  温度钳制、 沉稳折算与结疤判定收口在本类，接线侧只能发事件不能
- `DragonbloodSpec` data class，`core/host/inkdragonblood/InkdragonbloodModel.kt:14`，文件 73 行 —— 龙血竭规格（不可变，外部只读）。 @property resinPurity 树脂纯度，钳到 [0, 1]（判据①）。 @property 
- `DragonbloodState` data class，`core/host/inkdragonblood/InkdragonbloodModel.kt:26`，文件 73 行 —— 龙血竭状态快照（不可变，外部只读）。 @property spec 当前龙血竭规格；未设纯度时纯度恒 0、温度恒 10（判据⑥ Empty 
- `InkdragonbloodEvent` sealed interface，`core/host/inkdragonblood/InkdragonbloodModel.kt:33`，文件 73 行 —— 事件封闭集合：龙血竭发动作，沉稳规则收口在 [InkdragonbloodHost]。 *
- `InkdragonbloodMark` enum class，`core/host/inkdragonblood/InkdragonbloodModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  结疤  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkdragonbloodStage` enum class，`core/host/inkdragonblood/InkdragonbloodModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  scarred） Empty（未设纯度） Failed。 *
- `InkdragonbloodStats` data class，`core/host/inkdragonblood/InkdragonbloodStats.kt:12`，文件 36 行 —— 龙血竭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
