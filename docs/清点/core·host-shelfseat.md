# core / host/shelfseat 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfseatHost` class，`core/host/shelfseat/ShelfseatHost.kt:24`，文件 245 行 —— 书架座凳状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座高  凳宽钳制 与靠背判定收口在本类，接线侧只能发事件不能就地改状
- `SeatSpec` data class，`core/host/shelfseat/ShelfseatModel.kt:15`，文件 74 行 —— 座凳规格（不可变，外部只读）。 @property seatHeightMm 座面高 mm，钳到 [350, 520]，越界计 clampe
- `SeatState` data class，`core/host/shelfseat/ShelfseatModel.kt:27`，文件 74 行 —— 座凳状态快照（不可变，外部只读）。 @property spec 当前座凳规格；未设座面高时两维取下限（判据⑥ Empty）。 @prope
- `ShelfseatEvent` sealed interface，`core/host/shelfseat/ShelfseatModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，座高  凳宽钳制与靠背判定规则收口在 [ShelfseatHost]。 *
- `ShelfseatMark` enum class，`core/host/shelfseat/ShelfseatModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  需加靠背  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelfseatStage` enum class，`core/host/shelfseat/ShelfseatModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  needsBack） Empty（未设座面高） Failed。 *
- `ShelfseatStats` data class，`core/host/shelfseat/ShelfseatStats.kt:11`，文件 35 行 —— 书架座凳统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
