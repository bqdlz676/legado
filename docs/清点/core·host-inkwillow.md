# core / host/inkwillow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkwillowHost` class，`core/host/inkwillow/InkwillowHost.kt:23`，文件 256 行 —— 墨柳状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，丝数  垂度钳制、 风摆姿态折算与垂乱判定收口在本类，接线侧只能发事件不
- `WillowSpec` data class，`core/host/inkwillow/InkwillowModel.kt:14`，文件 73 行 —— 墨柳规格（不可变，外部只读）。 @property threadCount 柳丝数，钳到 [5, 30]（判据①）。 @property i
- `WillowState` data class，`core/host/inkwillow/InkwillowModel.kt:26`，文件 73 行 —— 墨柳状态快照（不可变，外部只读）。 @property spec 当前墨柳规格；未设柳丝时丝数恒 0、垂度恒 0（判据⑥ Empty 口径）
- `InkwillowEvent` sealed interface，`core/host/inkwillow/InkwillowModel.kt:33`，文件 73 行 —— 事件封闭集合：柳侧发动作，丝数  垂度规则收口在 [InkwillowHost]。 *
- `InkwillowMark` enum class，`core/host/inkwillow/InkwillowModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  垂乱  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkwillowStage` enum class，`core/host/inkwillow/InkwillowModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tangled） Empty（未设柳丝） Failed。 *
- `InkwillowStats` data class，`core/host/inkwillow/InkwillowStats.kt:12`，文件 36 行 —— 墨柳统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
