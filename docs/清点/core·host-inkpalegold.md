# core / host/inkpalegold 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkpalegoldHost` class，`core/host/inkpalegold/InkpalegoldHost.kt:17`，文件 243 行 —— 淡金状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，金粉与胶稠度 钳制、光泽折算与泛灰判定收口在本类，接线侧只能发事件不能就
- `PalegoldSpec` data class，`core/host/inkpalegold/InkpalegoldModel.kt:14`，文件 73 行 —— 淡金规格（不可变，外部只读）。 @property goldRatio 金粉浓度，钳到 [0, 1]（判据①）。 @property glu
- `PalegoldState` data class，`core/host/inkpalegold/InkpalegoldModel.kt:26`，文件 73 行 —— 淡金状态快照（不可变，外部只读）。 @property spec 当前规格；未设金粉时金粉取下限、胶稠度取下限（判据⑥ Empty）。 @p
- `InkpalegoldEvent` sealed interface，`core/host/inkpalegold/InkpalegoldModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，淡金规则收口在 [InkpalegoldHost]。 *
- `InkpalegoldMark` enum class，`core/host/inkpalegold/InkpalegoldModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  泛灰  同参幂等  拒入  非法输入进 Failed。 *
- `InkpalegoldStage` enum class，`core/host/inkpalegold/InkpalegoldModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  greyed） Empty（未设金粉） Failed。 *
- `InkpalegoldStats` data class，`core/host/inkpalegold/InkpalegoldStats.kt:12`，文件 36 行 —— 淡金统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
