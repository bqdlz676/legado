# core / host/shelfsele 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelseleHost` class，`core/host/shelfsele/ShelseleHost.kt:17`，文件 249 行 —— 月牙饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，开口角钳制、 咬合节奏折算与失衡判定收口在本类，接线侧只能发事件不能就
- `SeleSpec` data class，`core/host/shelfsele/ShelseleModel.kt:14`，文件 73 行 —— 月牙饰规格（不可变，外部只读）。 @property openingAngleDeg 开口角（度），钳到 [20, 180]（判据①）。 @
- `SeleState` data class，`core/host/shelfsele/ShelseleModel.kt:26`，文件 73 行 —— 月牙饰状态快照（不可变，外部只读）。 @property spec 当前月牙饰规格；未设开口角时角度恒 0、弧深恒 0f（判据⑥ Empty
- `ShelseleEvent` sealed interface，`core/host/shelfsele/ShelseleModel.kt:33`，文件 73 行 —— 事件封闭集合：月牙饰发动作，咬合规则收口在 [ShelseleHost]。 *
- `ShelseleMark` enum class，`core/host/shelfsele/ShelseleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  失衡  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelseleStage` enum class，`core/host/shelfsele/ShelseleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  lopsided） Empty（未设开口角） Failed。 *
- `ShelseleStats` data class，`core/host/shelfsele/ShelseleStats.kt:12`，文件 36 行 —— 月牙饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
