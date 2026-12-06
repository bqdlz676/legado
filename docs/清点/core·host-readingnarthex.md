# core / host/readingnarthex 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingnarthexHost` class，`core/host/readingnarthex/ReadingnarthexHost.kt:17`，文件 249 行 —— 阅读前廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊柱数与门洞宽钳制、 入内缓冲折算与穿堂风判定收口在本类，接线侧只能
- `NarthexSpec` data class，`core/host/readingnarthex/ReadingnarthexModel.kt:14`，文件 73 行 —— 阅读前廊规格（不可变，外部只读）。 @property columnCount 廊柱数，钳到 [2, 24]，越界计 clamped（判据①
- `NarthexState` data class，`core/host/readingnarthex/ReadingnarthexModel.kt:26`，文件 73 行 —— 阅读前廊状态快照（不可变，外部只读）。 @property spec 当前廊柱数与门洞宽；未设廊柱时廊柱取下限、门洞宽取下限（判据⑥ Emp
- `ReadingnarthexEvent` sealed interface，`core/host/readingnarthex/ReadingnarthexModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，廊柱数  门洞宽钳制与穿堂风判定收口在 [ReadingnarthexHost]。 *
- `ReadingnarthexMark` enum class，`core/host/readingnarthex/ReadingnarthexModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  穿堂  同参幂等  拒入  非法输入进 Failed。 *
- `ReadingnarthexStage` enum class，`core/host/readingnarthex/ReadingnarthexModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  draughty） Empty（未设廊柱） Failed。 *
- `ReadingnarthexStats` data class，`core/host/readingnarthex/ReadingnarthexStats.kt:12`，文件 36 行 —— 阅读前廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
