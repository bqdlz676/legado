# core / host/readingherbarium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingherbariumHost` class，`core/host/readingherbarium/ReadingherbariumHost.kt:23`，文件 249 行 —— 标本室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册数  干湿度钳制、 保存年限折算与虫蛀判定收口在本类，接线侧只能发事
- `HerbariumSpec` data class，`core/host/readingherbarium/ReadingherbariumModel.kt:14`，文件 73 行 —— 标本室规格（不可变，外部只读）。 @property specimenBookCount 标本册数，钳到 [1, 200]（判据①）。 @p
- `HerbariumState` data class，`core/host/readingherbarium/ReadingherbariumModel.kt:26`，文件 73 行 —— 标本室状态快照（不可变，外部只读）。 @property spec 当前标本室规格；未设册数时册数恒 1、干湿度比恒 0（判据⑥ Empty
- `ReadingherbariumEvent` sealed interface，`core/host/readingherbarium/ReadingherbariumModel.kt:33`，文件 73 行 —— 事件封闭集合：标本室发动作，册数  干湿度规则收口在 [ReadingherbariumHost]。 *
- `ReadingherbariumMark` enum class，`core/host/readingherbarium/ReadingherbariumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  虫蛀  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingherbariumStage` enum class，`core/host/readingherbarium/ReadingherbariumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  infested） Empty（未设册数） Failed。 *
- `ReadingherbariumStats` data class，`core/host/readingherbarium/ReadingherbariumStats.kt:12`，文件 36 行 —— 标本室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
