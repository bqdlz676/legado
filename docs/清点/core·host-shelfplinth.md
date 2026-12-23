# core / host/shelfplinth 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfplinthHost` class，`core/host/shelfplinth/ShelfplinthHost.kt:24`，文件 244 行 —— 书架踢脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，防潮裕度折算与 贴墙判定、钳制回落规则收口在本类，接线侧只能发事件不
- `PlinthSpec` data class，`core/host/shelfplinth/ShelfplinthModel.kt:15`，文件 75 行 ⚠同名3处 —— 书架踢脚规格（不可变，外部只读）。 @property plinthHeightMm 踢脚高（毫米），钳到 [0,150]，越界计 clam
- `PlinthState` data class，`core/host/shelfplinth/ShelfplinthModel.kt:27`，文件 75 行 ⚠同名3处 —— 书架踢脚状态快照（不可变，外部只读）。 @property spec 当前踢脚高与离墙距；未设踢脚高时为 Empty（判据⑥）。 @prop
- `ShelfplinthEvent` sealed interface，`core/host/shelfplinth/ShelfplinthModel.kt:34`，文件 75 行 —— 事件封闭集合：设踢脚高  设离墙距  复位；钳制、贴墙与幂等规则收口在 [ShelfplinthHost]。 *
- `ShelfplinthMark` enum class，`core/host/shelfplinth/ShelfplinthModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  踢脚高或离墙距钳制  贴墙触发  连续相同幂等  拒入  非法输入。 *
- `ShelfplinthStage` enum class，`core/host/shelfplinth/ShelfplinthModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  snugAgainstWall） Empty（未设踢脚高） Failed。 
- `ShelfplinthStats` data class，`core/host/shelfplinth/ShelfplinthStats.kt:13`，文件 39 行 —— 书架踢脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
