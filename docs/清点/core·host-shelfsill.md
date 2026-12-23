# core / host/shelfsill 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfsillHost` class，`core/host/shelfsill/ShelfsillHost.kt:23`，文件 245 行 —— 窗台板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度钳制、 便利折算与遮光判定收口在本类，接线侧只能发事件不能就地改状
- `SillSpec` data class，`core/host/shelfsill/ShelfsillModel.kt:14`，文件 73 行 —— 窗台板规格（不可变，外部只读）。 @property sillDepthMm 窗台深（毫米）；钳到 [60, 400]（判据①）。 @pro
- `SillState` data class，`core/host/shelfsill/ShelfsillModel.kt:26`，文件 73 行 —— 窗台板状态快照（不可变，外部只读）。 @property spec 当前窗台板规格；未设窗台深时深度取下限、窗高 0（判据⑥ Empty 口
- `ShelfsillEvent` sealed interface，`core/host/shelfsill/ShelfsillModel.kt:33`，文件 73 行 —— 事件封闭集合：窗台板侧发动作，便利折算与遮光判定收口在 [ShelfsillHost]。 *
- `ShelfsillMark` enum class，`core/host/shelfsill/ShelfsillModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  遮光  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfsillStage` enum class，`core/host/shelfsill/ShelfsillModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  shading） Empty（未设窗台深） Failed。 *
- `ShelfsillStats` data class，`core/host/shelfsill/ShelfsillStats.kt:12`，文件 36 行 —— 窗台板统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
