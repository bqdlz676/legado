# core / host/readingstair 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingstairHost` class，`core/host/readingstair/ReadingstairHost.kt:24`，文件 270 行 —— 阅读阶梯状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，踏步高  踏面深钳制、 舒适度折算与陡危判定收口在本类，接线侧只能发
- `StairSpec` data class，`core/host/readingstair/ReadingstairModel.kt:14`，文件 73 行 —— 阶梯规格（不可变，外部只读）。 @property riserMm 踏步高（毫米），钳到 [120, 220]（判据①）。 @propert
- `StairState` data class，`core/host/readingstair/ReadingstairModel.kt:26`，文件 73 行 —— 阶梯状态快照（不可变，外部只读）。 @property spec 当前阶梯规格；未设踏步时踏步高恒 170、踏面深恒 300（判据⑥ Emp
- `ReadingstairEvent` sealed interface，`core/host/readingstair/ReadingstairModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读阶梯发动作，踏步高  踏面深规则收口在 [ReadingstairHost]。 *
- `ReadingstairMark` enum class，`core/host/readingstair/ReadingstairModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  陡危  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingstairStage` enum class，`core/host/readingstair/ReadingstairModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  steep） Empty（未设踏步） Failed。 *
- `ReadingstairStats` data class，`core/host/readingstair/ReadingstairStats.kt:12`，文件 36 行 —— 阅读阶梯统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
