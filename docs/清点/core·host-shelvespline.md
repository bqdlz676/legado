# core / host/shelvespline 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelvesplineHost` class，`core/host/shelvespline/ShelvesplineHost.kt:23`，文件 257 行 —— 书架花键状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，键槽数  键宽钳制、 平稳度折算与打滑判定收口在本类，接线侧只能发事
- `SplineSpec` data class，`core/host/shelvespline/ShelvesplineModel.kt:14`，文件 73 行 —— 花键规格（不可变，外部只读）。 @property splineCount 键槽数，钳到 [2, 16]（判据①）。 @property k
- `SplineState` data class，`core/host/shelvespline/ShelvesplineModel.kt:26`，文件 73 行 —— 花键状态快照（不可变，外部只读）。 @property spec 当前花键规格；未设键槽时键槽数恒 0、键宽 0（判据⑥ Empty 口径）
- `ShelvesplineEvent` sealed interface，`core/host/shelvespline/ShelvesplineModel.kt:33`，文件 73 行 —— 事件封闭集合：书架花键发动作，键槽数  键宽规则收口在 [ShelvesplineHost]。 *
- `ShelvesplineMark` enum class，`core/host/shelvespline/ShelvesplineModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  打滑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelvesplineStage` enum class，`core/host/shelvespline/ShelvesplineModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  slipping） Empty（未设键槽） Failed。 *
- `ShelvesplineStats` data class，`core/host/shelvespline/ShelvesplineStats.kt:12`，文件 36 行 —— 书架花键统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
