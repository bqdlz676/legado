# core / host/readingnook 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingnookHost` class，`core/host/readingnook/ReadingnookHost.kt:22`，文件 244 行 —— 读书角落状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，角宽钳制、 舒适度折算与偏挤判定收口在本类，接线侧只能发事件不能就地
- `NookSpec` data class，`core/host/readingnook/ReadingnookModel.kt:14`，文件 73 行 —— 角落规格（不可变，外部只读）。 @property nookWidthDp 读书角宽度（dp），钳到 [160, 900]（判据①）。 @p
- `NookState` data class，`core/host/readingnook/ReadingnookModel.kt:26`，文件 73 行 —— 角落状态快照（不可变，外部只读）。 @property spec 当前角落规格；未设角宽时角宽恒 0、家具占宽 0（判据⑥ Empty 口径
- `ReadingnookEvent` sealed interface，`core/host/readingnook/ReadingnookModel.kt:33`，文件 73 行 —— 事件封闭集合：读书角发动作，角落规则收口在 [ReadingnookHost]。 *
- `ReadingnookMark` enum class，`core/host/readingnook/ReadingnookModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  偏挤  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingnookStage` enum class，`core/host/readingnook/ReadingnookModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tight） Empty（未设角宽） Failed。 *
- `ReadingnookStats` data class，`core/host/readingnook/ReadingnookStats.kt:12`，文件 36 行 —— 读书角落统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
