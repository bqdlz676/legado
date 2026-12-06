# core / host/shelftier 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ShelftierHost` class，`core/host/shelftier/ShelftierHost.kt:25`，文件 236 行 —— 书架层档状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，适配率折算与 书脊挤压判定、钳制回落规则收口在本类，接线侧只能发事件
- `TierSpec` data class，`core/host/shelftier/ShelftierModel.kt:15`，文件 75 行 ⚠同名2处 —— 书架层档规格（不可变，外部只读）。 @property tierHeightMm 层档高（毫米），钳到 [150,450]，越界计 clam
- `TierState` data class，`core/host/shelftier/ShelftierModel.kt:27`，文件 75 行 —— 书架层档状态快照（不可变，外部只读）。 @property spec 当前层档高与最高书高；未设层高时为 Empty（判据⑥）。 @prop
- `ShelftierEvent` sealed interface，`core/host/shelftier/ShelftierModel.kt:34`，文件 75 行 —— 事件封闭集合：设层档高  设最高书高  复位；钳制、挤压与幂等规则收口在 [ShelftierHost]。 *
- `ShelftierMark` enum class，`core/host/shelftier/ShelftierModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  层档高或书高钳制  书脊挤压触发  连续相同幂等  拒入  非法输入。 *
- `ShelftierStage` enum class，`core/host/shelftier/ShelftierModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  squeezed） Empty（未设层高） Failed。 *
- `ShelftierStats` data class，`core/host/shelftier/ShelftierStats.kt:13`，文件 39 行 —— 书架层档统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
