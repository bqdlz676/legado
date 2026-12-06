# core / host/inkorchid 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkorchidHost` class，`core/host/inkorchid/InkorchidHost.kt:24`，文件 246 行 —— 墨兰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，飘逸度折算与 板滞判定、钳制回落规则收口在本类，接线侧只能发事件不能就地
- `OrchidSpec` data class，`core/host/inkorchid/InkorchidModel.kt:15`，文件 75 行 —— 墨兰规格（不可变，外部只读）。 @property leafWidthMm 叶宽（毫米），钳到 [2,20]，越界计 clamped（判据①
- `OrchidState` data class，`core/host/inkorchid/InkorchidModel.kt:27`，文件 75 行 —— 墨兰状态快照（不可变，外部只读）。 @property spec 当前叶宽与墨润；未设叶宽时为 Empty（判据⑥）。 @property 
- `InkorchidEvent` sealed interface，`core/host/inkorchid/InkorchidModel.kt:34`，文件 75 行 —— 事件封闭集合：设叶宽  设墨润  复位；钳制、板滞与幂等规则收口在 [InkorchidHost]。 *
- `InkorchidMark` enum class，`core/host/inkorchid/InkorchidModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  叶宽或墨润钳制  板滞触发  连续相同幂等  拒入  非法输入。 *
- `InkorchidStage` enum class，`core/host/inkorchid/InkorchidModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  stiff） Empty（未设叶宽） Failed。 *
- `InkorchidStats` data class，`core/host/inkorchid/InkorchidStats.kt:13`，文件 39 行 —— 墨兰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
