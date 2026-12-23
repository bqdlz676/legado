# core / host/inkstippling 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkstipplingHost` class，`core/host/inkstippling/InkstipplingHost.kt:22`，文件 246 行 —— 墨点皴状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，点数  疏密钳制、 覆盖度折算与过密判定收口在本类，接线侧只能发事件不
- `StippleSpec` data class，`core/host/inkstippling/InkstipplingModel.kt:14`，文件 73 行 —— 点法规格（不可变，外部只读）。 @property dotCount 墨点数，钳到 [0, 5000]（判据①）。 @property de
- `StippleState` data class，`core/host/inkstippling/InkstipplingModel.kt:26`，文件 73 行 —— 点法状态快照（不可变，外部只读）。 @property spec 当前点法规格；未设点数时点数恒 0、疏密 0（判据⑥ Empty 口径）。
- `InkstipplingEvent` sealed interface，`core/host/inkstippling/InkstipplingModel.kt:33`，文件 73 行 —— 事件封闭集合：点法发动作，点数  疏密钳制、覆盖与过密判定收口在 [InkstipplingHost]。 *
- `InkstipplingMark` enum class，`core/host/inkstippling/InkstipplingModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  过密  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkstipplingStage` enum class，`core/host/inkstippling/InkstipplingModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overDense） Empty（未设点数） Failed。 *
- `InkstipplingStats` data class，`core/host/inkstippling/InkstipplingStats.kt:12`，文件 36 行 —— 墨点皴统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
