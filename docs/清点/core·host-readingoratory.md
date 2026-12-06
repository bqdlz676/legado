# core / host/readingoratory 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingoratoryHost` class，`core/host/readingoratory/ReadingoratoryHost.kt:17`，文件 255 行 —— 阅读祈祷室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛位宽  烛照度钳制、 专注度折算与昏暗判定收口在本类，接线侧只能
- `OratorySpec` data class，`core/host/readingoratory/ReadingoratoryModel.kt:14`，文件 73 行 —— 祈祷室规格（不可变，外部只读）。 @property nicheWidthMm 龛位宽（毫米），钳到 [400, 1600]（判据①）。 @
- `OratoryState` data class，`core/host/readingoratory/ReadingoratoryModel.kt:26`，文件 73 行 —— 祈祷室状态快照（不可变，外部只读）。 @property spec 当前祈祷室规格；未设龛位时龛位宽恒 400、烛照度恒 10（判据⑥ Em
- `ReadingoratoryEvent` sealed interface，`core/host/readingoratory/ReadingoratoryModel.kt:33`，文件 73 行 —— 事件封闭集合：祈祷室发动作，龛位宽  烛照度规则收口在 [ReadingoratoryHost]。 *
- `ReadingoratoryMark` enum class，`core/host/readingoratory/ReadingoratoryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  昏暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingoratoryStage` enum class，`core/host/readingoratory/ReadingoratoryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dim） Empty（未设龛位） Failed。 *
- `ReadingoratoryStats` data class，`core/host/readingoratory/ReadingoratoryStats.kt:12`，文件 36 行 —— 阅读祈祷室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
