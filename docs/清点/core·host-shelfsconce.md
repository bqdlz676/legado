# core / host/shelfsconce 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfsconceHost` class，`core/host/shelfsconce/ShelfsconceHost.kt:23`，文件 232 行 —— 书架壁灯座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，照明覆盖  补灯公式与钳制回落规则收口在本类，接线侧只能发事件不能
- `SconceSpec` data class，`core/host/shelfsconce/ShelfsconceModel.kt:15`，文件 78 行 —— 壁灯座规格（不可变，外部只读）。 @property lampCount 灯数，钳到 [0,12]，越界计 clamped（判据①）。 @p
- `SconceState` data class，`core/host/shelfsconce/ShelfsconceModel.kt:27`，文件 78 行 —— 壁灯座状态快照（不可变，外部只读）。 @property spec 当前灯数与书数；未设灯数时为 Empty（判据⑥）。 @property
- `ShelfsconceEvent` sealed interface，`core/host/shelfsconce/ShelfsconceModel.kt:34`，文件 78 行 —— 事件封闭集合：设灯数  设书数  复位；钳制、补灯与幂等规则收口在 [ShelfsconceHost]。 *
- `ShelfsconceMark` enum class，`core/host/shelfsconce/ShelfsconceModel.kt:47`，文件 78 行 —— 本包内收口标记：常规接受  灯数或书数钳制  补灯触发  无书满覆盖  连续相同幂等  拒入  非法输入。 *
- `ShelfsconceStage` enum class，`core/host/shelfsconce/ShelfsconceModel.kt:72`，文件 78 行 —— 宿主四态：Ready  Degraded（有 clamped  needMore） Empty（未设灯数） Failed。 *
- `ShelfsconceStats` data class，`core/host/shelfsconce/ShelfsconceStats.kt:13`，文件 41 行 —— 壁灯座统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
