# core / host/inklapis 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InklapisHost` class，`core/host/inklapis/InklapisHost.kt:23`，文件 258 行 —— 青金墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粒径  胶量钳制、 闪烁度折算与沉底判定收口在本类，接线侧只能发事件不
- `LapisSpec` data class，`core/host/inklapis/InklapisModel.kt:14`，文件 73 行 —— 青金墨规格（不可变，外部只读）。 @property particleMicron 矿粉粒径（微米），钳到 [0.5, 60]，越界计 cl
- `LapisState` data class，`core/host/inklapis/InklapisModel.kt:26`，文件 73 行 —— 青金墨状态快照（不可变，外部只读）。 @property spec 当前墨料规格；未设粒径时粒径恒下限、胶量恒下限（判据⑥ Empty 口径
- `InklapisEvent` sealed interface，`core/host/inklapis/InklapisModel.kt:33`，文件 73 行 —— 事件封闭集合：墨料发动作，粒径  胶量钳制与沉底判定规则收口在 [InklapisHost]。 *
- `InklapisMark` enum class，`core/host/inklapis/InklapisModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  墨料沉底  同参幂等  空态或 Failed 拒入  非有限输入。 *
- `InklapisStage` enum class，`core/host/inklapis/InklapisModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  settled） Empty（未设粒径） Failed。 *
- `InklapisStats` data class，`core/host/inklapis/InklapisStats.kt:12`，文件 36 行 —— 青金墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
