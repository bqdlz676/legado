# core / host/shelfstile 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfstileHost` class，`core/host/shelfstile/ShelfstileHost.kt:23`，文件 257 行 —— 书架槛阶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，门槛高  踏面深钳制、 省力度折算与磕碰判定收口在本类，接线侧只能发
- `StileSpec` data class，`core/host/shelfstile/ShelfstileModel.kt:14`，文件 73 行 —— 槛阶规格（不可变，外部只读）。 @property thresholdHeightMm 门槛高（毫米），钳到 [0, 120]（判据①）。 
- `StileState` data class，`core/host/shelfstile/ShelfstileModel.kt:26`，文件 73 行 —— 槛阶状态快照（不可变，外部只读）。 @property spec 当前槛阶规格；未设门槛时门槛高恒 0、踏面深恒 80（判据⑥ Empty 
- `ShelfstileEvent` sealed interface，`core/host/shelfstile/ShelfstileModel.kt:33`，文件 73 行 —— 事件封闭集合：书架槛阶发动作，门槛高  踏面深规则收口在 [ShelfstileHost]。 *
- `ShelfstileMark` enum class，`core/host/shelfstile/ShelfstileModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  磕碰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfstileStage` enum class，`core/host/shelfstile/ShelfstileModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stubbed） Empty（未设门槛） Failed。 *
- `ShelfstileStats` data class，`core/host/shelfstile/ShelfstileStats.kt:12`，文件 36 行 —— 书架槛阶统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
