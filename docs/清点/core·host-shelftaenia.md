# core / host/shelftaenia 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelftaeniaHost` class，`core/host/shelftaenia/ShelftaeniaHost.kt:17`，文件 250 行 —— 带饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带宽钳制、 节奏折算与松脱判定收口在本类，接线侧只能发事件不能就地改状态
- `TaeniaSpec` data class，`core/host/shelftaenia/ShelftaeniaModel.kt:14`，文件 73 行 —— 带饰规格（不可变，外部只读）。 @property bandWidthMm 束带带宽（mm），钳到 [2, 40]（判据①）。 @prope
- `TaeniaState` data class，`core/host/shelftaenia/ShelftaeniaModel.kt:26`，文件 73 行 —— 带饰状态快照（不可变，外部只读）。 @property spec 当前带饰规格；未设带宽时带宽恒 0、圈数 0（判据⑥ Empty 口径）。
- `ShelftaeniaEvent` sealed interface，`core/host/shelftaenia/ShelftaeniaModel.kt:33`，文件 73 行 —— 事件封闭集合：带饰发动作，束带节奏与松脱规则收口在 [ShelftaeniaHost]。 *
- `ShelftaeniaMark` enum class，`core/host/shelftaenia/ShelftaeniaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  松脱  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelftaeniaStage` enum class，`core/host/shelftaenia/ShelftaeniaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  loosened） Empty（未设带宽） Failed。 *
- `ShelftaeniaStats` data class，`core/host/shelftaenia/ShelftaeniaStats.kt:12`，文件 36 行 —— 带饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
