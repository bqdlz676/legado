# core / host/shelfalure 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfalureHost` class，`core/host/shelfalure/ShelfalureHost.kt:23`，文件 249 行 —— 书架廊道状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊宽  人流密度钳制、 顺畅度折算与壅塞判定收口在本类，接线侧只能发
- `AlureSpec` data class，`core/host/shelfalure/ShelfalureModel.kt:15`，文件 74 行 —— 廊道规格（不可变，外部只读）。 @property aileWidthCm 廊宽（厘米），钳到 [60, 200]（判据①）。 @prope
- `AlureState` data class，`core/host/shelfalure/ShelfalureModel.kt:27`，文件 74 行 —— 廊道状态快照（不可变，外部只读）。 @property spec 当前廊道规格；未设廊宽时宽取下限、密度取下限（判据⑥ Empty）。 @p
- `ShelfalureEvent` sealed interface，`core/host/shelfalure/ShelfalureModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，廊道规则收口在 [ShelfalureHost]。 *
- `AlureMark` enum class，`core/host/shelfalure/ShelfalureModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  壅塞  同参幂等  拒入  非有限输入进 Failed。 *
- `AlureStage` enum class，`core/host/shelfalure/ShelfalureModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  congested） Empty（未设廊宽） Failed。 *
- `ShelfalureStats` data class，`core/host/shelfalure/ShelfalureStats.kt:12`，文件 36 行 —— 书架廊道统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
