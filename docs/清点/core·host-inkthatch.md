# core / host/inkthatch 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkthatchHost` class，`core/host/inkthatch/InkthatchHost.kt:23`，文件 238 行 —— 屋檐墨瓦排布状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，檐宽钳制、 覆盖密度折算与漏雨判定收口在本类，接线侧只能发事件不
- `ThatchSpec` data class，`core/host/inkthatch/InkthatchModel.kt:14`，文件 73 行 —— 茅檐规格（不可变，外部只读）。 @property eaveWidthDp 屋檐宽度（dp），钳到 [120, 900]（判据①）。 @pr
- `ThatchState` data class，`core/host/inkthatch/InkthatchModel.kt:26`，文件 73 行 —— 茅檐状态快照（不可变，外部只读）。 @property spec 当前茅檐规格；未设檐宽时宽度恒 0、瓦数 0（判据⑥ Empty 口径）。
- `InkthatchEvent` sealed interface，`core/host/inkthatch/InkthatchModel.kt:33`，文件 73 行 —— 事件封闭集合：屋檐侧发动作，覆盖规则收口在 [InkthatchHost]。 *
- `InkthatchMark` enum class，`core/host/inkthatch/InkthatchModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  漏雨  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkthatchStage` enum class，`core/host/inkthatch/InkthatchModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  leaking） Empty（未设檐宽） Failed。 *
- `InkthatchStats` data class，`core/host/inkthatch/InkthatchStats.kt:12`，文件 36 行 —— 墨茅檐统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
