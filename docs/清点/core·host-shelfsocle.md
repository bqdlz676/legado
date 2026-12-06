# core / host/shelfsocle 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfsocleHost` class，`core/host/shelfsocle/ShelfsocleHost.kt:23`，文件 247 行 —— 书架底座线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，线脚高  凸出量钳制、 稳重视感折算与绊脚判定收口在本类，接线侧
- `SocleSpec` data class，`core/host/shelfsocle/ShelfsocleModel.kt:14`，文件 73 行 —— 线脚规格（不可变，外部只读）。 @property mouldingHeightMm 线脚高（毫米），钳到 [0, 180]，越界计 cla
- `SocleState` data class，`core/host/shelfsocle/ShelfsocleModel.kt:26`，文件 73 行 —— 线脚状态快照（不可变，外部只读）。 @property spec 当前线脚规格；未设线脚高时高与凸出量恒 0（判据⑥ Empty 口径）。 
- `ShelfsocleEvent` sealed interface，`core/host/shelfsocle/ShelfsocleModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，线脚高  凸出量钳制与绊脚判定规则收口在 [ShelfsocleHost]。 *
- `ShelfsocleMark` enum class，`core/host/shelfsocle/ShelfsocleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  绊脚  重复幂等  空态或 Failed 拒入  非有限输入进 Failed。 *
- `ShelfsocleStage` enum class，`core/host/shelfsocle/ShelfsocleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tripHazard） Empty（未设线脚高） Failed。 *
- `ShelfsocleStats` data class，`core/host/shelfsocle/ShelfsocleStats.kt:12`，文件 36 行 —— 书架底座线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
