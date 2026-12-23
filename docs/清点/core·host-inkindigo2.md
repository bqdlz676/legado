# core / host/inkindigo2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `IndigoSpec` data class，`core/host/inkindigo2/IndigoModel.kt:14`，文件 80 行 ⚠同名2处 —— 靛青墨规格（不可变，外部只读）。 @property fermentRatio 发酵比归一值，构造时校验 ∈ [0, 1]（判据①）。 @p
- `IndigoState` data class，`core/host/inkindigo2/IndigoModel.kt:32`，文件 80 行 ⚠同名2处 —— 靛青墨状态快照（不可变，外部只读）。 @property spec 当前规格。 @property depth 墨缸浓度，按判据③折算并钳到
- `IndigoEvent` sealed class，`core/host/inkindigo2/IndigoModel.kt:40`，文件 80 行 —— 事件封闭集合：靛青墨发动作，发酵  石灰  开缸  复位规则收口在 [Inkindigo2Host]。 *
- `IndigoMark` enum class，`core/host/inkindigo2/IndigoModel.kt:56`，文件 80 行 —— 本包内收口标记：常规接受  越界钳制  开缸达成  同参幂等  非有限输入进 INVALID。 *
- `IndigoStage` enum class，`core/host/inkindigo2/IndigoModel.kt:74`，文件 80 行 —— 宿主四态：Shallow（初始） Steeping（已开缸未成） Deep（开缸达成） Reset（已复位）。 *
- `Inkindigo2Host` class，`core/host/inkindigo2/Inkindigo2Host.kt:16`，文件 204 行 —— 靛青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，发酵比  石灰比钳制、 浓度折算与开缸判定收口在本类，接线侧只能发事件
- `Inkindigo2Stats` data class，`core/host/inkindigo2/Inkindigo2Stats.kt:12`，文件 64 行 —— 靛青墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
