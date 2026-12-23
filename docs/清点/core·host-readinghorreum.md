# core / host/readinghorreum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinghorreumHost` class，`core/host/readinghorreum/ReadinghorreumHost.kt:17`，文件 228 行 —— 阅读谷仓状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，囤间  气窗钳制、 干爽折算与霉变判定收口在本类，接线侧只能发事件不
- `HorreumSpec` data class，`core/host/readinghorreum/ReadinghorreumModel.kt:14`，文件 73 行 —— 谷仓规格（不可变，外部只读）。 @property bayCount 囤间数，钳到 [1, 12]（判据①）。 @property vent
- `HorreumState` data class，`core/host/readinghorreum/ReadinghorreumModel.kt:26`，文件 73 行 —— 谷仓状态快照（不可变，外部只读）。 @property spec 当前谷仓规格；未设囤间时两数恒 0（判据⑥ Empty 口径）。 @pro
- `ReadinghorreumEvent` sealed interface，`core/host/readinghorreum/ReadinghorreumModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读谷仓发动作，干爽与霉变规则收口在 [ReadinghorreumHost]。 *
- `ReadinghorreumMark` enum class，`core/host/readinghorreum/ReadinghorreumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  霉变  同参幂等  空态拒入  非法输入进 Failed。 *
- `ReadinghorreumStage` enum class，`core/host/readinghorreum/ReadinghorreumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  mouldy） Empty（未设囤间） Failed。 *
- `ReadinghorreumStats` data class，`core/host/readinghorreum/ReadinghorreumStats.kt:12`，文件 36 行 —— 阅读谷仓统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
