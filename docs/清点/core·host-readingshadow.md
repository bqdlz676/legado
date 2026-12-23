# core / host/readingshadow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingshadowHost` class，`core/host/readingshadow/ReadingshadowHost.kt:23`，文件 243 行 —— 阅读阴影状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，投影钳制、 阴影深度折算与过暗判定收口在本类，接线侧只能发事件不能就
- `ShadowSpec` data class，`core/host/readingshadow/ReadingshadowModel.kt:14`，文件 73 行 —— 阴影规格（不可变，外部只读）。 @property castLengthDp 投影长度（dp），钳到 [0, 800]（判据①）。 @pro
- `ShadowState` data class，`core/host/readingshadow/ReadingshadowModel.kt:26`，文件 73 行 —— 阴影状态快照（不可变，外部只读）。 @property spec 当前阴影规格；未设投影时投影恒 0、高角恒 90（判据⑥ Empty 口径
- `ReadingshadowEvent` sealed interface，`core/host/readingshadow/ReadingshadowModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读侧发动作，阴影规则收口在 [ReadingshadowHost]。 *
- `ReadingshadowMark` enum class，`core/host/readingshadow/ReadingshadowModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  过暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingshadowStage` enum class，`core/host/readingshadow/ReadingshadowModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tooDark） Empty（未设投影） Failed。 *
- `ReadingshadowStats` data class，`core/host/readingshadow/ReadingshadowStats.kt:12`，文件 36 行 —— 阅读阴影统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
