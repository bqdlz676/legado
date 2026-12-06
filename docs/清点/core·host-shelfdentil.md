# core / host/shelfdentil 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfdentilHost` class，`core/host/shelfdentil/ShelfdentilHost.kt:17`，文件 249 行 —— 书架齿饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，齿数钳制、 节奏匀称度折算与崩齿判定收口在本类，接线侧只能发事件不能
- `DentilSpec` data class，`core/host/shelfdentil/ShelfdentilModel.kt:14`，文件 73 行 ⚠同名2处 —— 齿饰规格（不可变，外部只读）。 @property dentilCount 齿数，钳到 [4, 64]（判据①）。 @property ga
- `DentilState` data class，`core/host/shelfdentil/ShelfdentilModel.kt:26`，文件 73 行 ⚠同名2处 —— 齿饰状态快照（不可变，外部只读）。 @property spec 当前齿饰规格；未设齿数时齿数恒 0、间距 0（判据⑥ Empty 口径）。
- `ShelfdentilEvent` sealed interface，`core/host/shelfdentil/ShelfdentilModel.kt:33`，文件 73 行 —— 事件封闭集合：书架齿饰发动作，齿饰规则收口在 [ShelfdentilHost]。 *
- `ShelfdentilMark` enum class，`core/host/shelfdentil/ShelfdentilModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  崩齿  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfdentilStage` enum class，`core/host/shelfdentil/ShelfdentilModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  chipped） Empty（未设齿数） Failed。 *
- `ShelfdentilStats` data class，`core/host/shelfdentil/ShelfdentilStats.kt:12`，文件 36 行 —— 书架齿饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
