# core / host/shelffoot 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelffootHost` class，`core/host/shelffoot/ShelffootHost.kt:24`，文件 251 行 —— 书架地脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，脚垫厚度与地面坡度钳制、 水平裕度折算与需调平判定收口在本类，接线侧
- `FootSpec` data class，`core/host/shelffoot/ShelffootModel.kt:14`，文件 73 行 —— 地脚规格（不可变，外部只读）。 @property padThicknessMm 脚垫厚度（mm），钳到 [0, 30]（判据①）。 @pr
- `FootState` data class，`core/host/shelffoot/ShelffootModel.kt:26`，文件 73 行 —— 地脚状态快照（不可变，外部只读）。 @property spec 当前地脚规格；未设脚垫时厚度 0、坡度 0（判据⑥ Empty 口径）。 
- `ShelffootEvent` sealed interface，`core/host/shelffoot/ShelffootModel.kt:33`，文件 73 行 —— 事件封闭集合：地脚侧发动作，折算规则收口在 [ShelffootHost]。 *
- `ShelffootMark` enum class，`core/host/shelffoot/ShelffootModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需调平  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelffootStage` enum class，`core/host/shelffoot/ShelffootModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needsLeveling） Empty（未设脚垫） Failed。 *
- `ShelffootStats` data class，`core/host/shelffoot/ShelffootStats.kt:12`，文件 36 行 —— 书架地脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
