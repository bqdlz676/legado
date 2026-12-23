# core / host/readingpavement 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpavementHost` class，`core/host/readingpavement/ReadingpavementHost.kt:23`，文件 265 行 —— 阅读铺地状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，缝宽  摩擦钳制、 安稳度折算与打滑判定收口在本类，接线侧只能发事件
- `PavementSpec` data class，`core/host/readingpavement/ReadingpavementModel.kt:14`，文件 73 行 —— 铺地规格（不可变，外部只读）。 @property jointWidthMm 地砖缝宽（毫米），钳到 [0, 20]（判据①）。 @prop
- `PavementState` data class，`core/host/readingpavement/ReadingpavementModel.kt:26`，文件 73 行 —— 铺地状态快照（不可变，外部只读）。 @property spec 当前铺地规格；未设缝宽时缝宽恒 0、摩擦恒 0（判据⑥ Empty 口径）
- `ReadingpavementEvent` sealed interface，`core/host/readingpavement/ReadingpavementModel.kt:33`，文件 73 行 —— 事件封闭集合：铺地发动作，缝宽  摩擦规则收口在 [ReadingpavementHost]。 *
- `ReadingpavementMark` enum class，`core/host/readingpavement/ReadingpavementModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  打滑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpavementStage` enum class，`core/host/readingpavement/ReadingpavementModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  slippery） Empty（未设缝宽） Failed。 *
- `ReadingpavementStats` data class，`core/host/readingpavement/ReadingpavementStats.kt:12`，文件 36 行 —— 阅读铺地统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
