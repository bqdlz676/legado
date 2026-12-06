# core / host/inkmanganese 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkmanganeseHost` class，`core/host/inkmanganese/InkmanganeseHost.kt:17`，文件 246 行 —— 锰黑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锰矿比例钳制、 冷黑浓度折算与结块判定收口在本类，接线侧只能发事件不能就
- `ManganeseSpec` data class，`core/host/inkmanganese/InkmanganeseModel.kt:14`，文件 73 行 —— 锰黑规格（不可变，外部只读）。 @property oreRatio 锰矿比例，钳到 [0, 1]（判据①）。 @property bake
- `ManganeseState` data class，`core/host/inkmanganese/InkmanganeseModel.kt:26`，文件 73 行 —— 锰黑状态快照（不可变，外部只读）。 @property spec 当前锰黑规格；未设锰矿比例时恒 0f  0（判据⑥ Empty 口径）。 
- `InkmanganeseEvent` sealed interface，`core/host/inkmanganese/InkmanganeseModel.kt:33`，文件 73 行 —— 事件封闭集合：锰黑动作，冷黑浓度与结块规则收口在 [InkmanganeseHost]。 *
- `InkmanganeseMark` enum class，`core/host/inkmanganese/InkmanganeseModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  结块  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkmanganeseStage` enum class，`core/host/inkmanganese/InkmanganeseModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  caked） Empty（未设锰矿比例） Failed。 *
- `InkmanganeseStats` data class，`core/host/inkmanganese/InkmanganeseStats.kt:12`，文件 36 行 —— 锰黑统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
