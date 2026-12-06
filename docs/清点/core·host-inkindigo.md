# core / host/inkindigo 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkindigoHost` class，`core/host/inkindigo/InkindigoHost.kt:18`，文件 251 行 —— 靛青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，发酵  石灰钳制、 纯度折算与发灰判定收口在本类，接线侧只能发事件不能
- `IndigoSpec` data class，`core/host/inkindigo/InkindigoModel.kt:14`，文件 73 行 ⚠同名2处 —— 靛青规格（不可变，外部只读）。 @property fermentRatio 蓝草发酵度，钳到 [0, 1]（判据①）。 @property
- `IndigoState` data class，`core/host/inkindigo/InkindigoModel.kt:26`，文件 73 行 ⚠同名2处 —— 靛青状态快照（不可变，外部只读）。 @property spec 当前靛青规格；未设发酵时发酵度恒 0、石灰恒 0（判据⑥ Empty 口径
- `InkindigoEvent` sealed interface，`core/host/inkindigo/InkindigoModel.kt:33`，文件 73 行 —— 事件封闭集合：靛青墨发动作，纯度规则收口在 [InkindigoHost]。 *
- `InkindigoMark` enum class，`core/host/inkindigo/InkindigoModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发灰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkindigoStage` enum class，`core/host/inkindigo/InkindigoModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  greyish） Empty（未设发酵） Failed。 *
- `InkindigoStats` data class，`core/host/inkindigo/InkindigoStats.kt:12`，文件 36 行 —— 靛青墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
