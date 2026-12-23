# core / host/inknaplesyellow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InknaplesyellowHost` class，`core/host/inknaplesyellow/InknaplesyellowHost.kt:23`，文件 264 行 —— 拿浦黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度  含锡钳制、 暖黄明度折算与发黑判定收口在本类，接线侧只能发事
- `NaplesyellowSpec` data class，`core/host/inknaplesyellow/InknaplesyellowModel.kt:14`，文件 73 行 —— 拿浦黄墨规格（不可变，外部只读）。 @property purity 铅黄纯度，钳到 [0, 1]（判据①）。 @property tinR
- `NaplesyellowState` data class，`core/host/inknaplesyellow/InknaplesyellowModel.kt:26`，文件 73 行 —— 拿浦黄墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设纯度时纯度恒下限 0、含锡比恒下限 0（判据⑥ Empt
- `InknaplesyellowEvent` sealed interface，`core/host/inknaplesyellow/InknaplesyellowModel.kt:33`，文件 73 行 —— 事件封闭集合：拿浦黄墨发动作，纯度  含锡规则收口在 [InknaplesyellowHost]。 *
- `InknaplesyellowMark` enum class，`core/host/inknaplesyellow/InknaplesyellowModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发黑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InknaplesyellowStage` enum class，`core/host/inknaplesyellow/InknaplesyellowModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  blackened） Empty（未设纯度） Failed。 *
- `InknaplesyellowStats` data class，`core/host/inknaplesyellow/InknaplesyellowStats.kt:12`，文件 36 行 —— 拿浦黄墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
