# core / host/shelfrelief 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfreliefHost` class，`core/host/shelfrelief/ShelfreliefHost.kt:17`，文件 247 行 —— 书架浮雕板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浮凸高与底纹密 钳制、立体层次折算与磨平判定收口在本类，接线侧只能
- `ReliefSpec` data class，`core/host/shelfrelief/ShelfreliefModel.kt:14`，文件 73 行 ⚠同名2处 —— 浮雕板规格（不可变，外部只读）。 @property reliefHeightMm 浮凸高（毫米），钳到 [0.5, 12]（判据①）。 @
- `ReliefState` data class，`core/host/shelfrelief/ShelfreliefModel.kt:26`，文件 73 行 ⚠同名2处 —— 浮雕板状态快照（不可变，外部只读）。 @property spec 当前浮雕板规格；未设浮凸高时高度取下限、密度取下限（判据⑥ Empty）
- `ShelfreliefEvent` sealed interface，`core/host/shelfrelief/ShelfreliefModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，浮雕板规则收口在 [ShelfreliefHost]。 *
- `ShelfreliefMark` enum class，`core/host/shelfrelief/ShelfreliefModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  磨平  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelfreliefStage` enum class，`core/host/shelfrelief/ShelfreliefModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  worn） Empty（未设浮凸高） Failed。 *
- `ShelfreliefStats` data class，`core/host/shelfrelief/ShelfreliefStats.kt:12`，文件 36 行 —— 浮雕板统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
