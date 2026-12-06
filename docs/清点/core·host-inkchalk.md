# core / host/inkchalk 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkchalkHost` class，`core/host/inkchalk/InkchalkHost.kt:17`，文件 232 行 —— 白垩墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制、 遮盖亮度折算与粉化判定收口在本类，接线侧只能发事件不能就地
- `ChalkSpec` data class，`core/host/inkchalk/InkchalkModel.kt:14`，文件 73 行 —— 白垩墨规格（不可变，外部只读）。 @property calciteRatio 碳酸钙纯度比例，钳到 [0, 1]（判据①）。 @prope
- `ChalkState` data class，`core/host/inkchalk/InkchalkModel.kt:26`，文件 73 行 —— 白垩墨状态快照（不可变，外部只读）。 @property spec 当前白垩墨规格；未设白垩时两比例恒 0（判据⑥ Empty 口径）。 @
- `InkchalkEvent` sealed interface，`core/host/inkchalk/InkchalkModel.kt:33`，文件 73 行 —— 事件封闭集合：白垩墨发动作，遮盖与粉化规则收口在 [InkchalkHost]。 *
- `InkchalkMark` enum class，`core/host/inkchalk/InkchalkModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  粉化  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkchalkStage` enum class，`core/host/inkchalk/InkchalkModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  powdery） Empty（未设白垩） Failed。 *
- `InkchalkStats` data class，`core/host/inkchalk/InkchalkStats.kt:12`，文件 36 行 —— 白垩墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
