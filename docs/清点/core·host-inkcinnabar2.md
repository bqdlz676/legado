# core / host/inkcinnabar2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Inkcinnabar2Host` class，`core/host/inkcinnabar2/Inkcinnabar2Host.kt:20`，文件 260 行 —— 朱砂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，配比钳制、 明艳折算与封存判定收口在本类，接线侧只能发事件不能就地改状
- `CinnabarSpec` data class，`core/host/inkcinnabar2/Inkcinnabar2Model.kt:25`，文件 90 行 ⚠同名2处 —— 朱砂墨规格（不可变，外部只读）。 @property mercuryRatio 汞料配比，取值 [0, 1]：汞料越足朱色越沉（判据①）。 
- `CinnabarState` data class，`core/host/inkcinnabar2/Inkcinnabar2Model.kt:37`，文件 90 行 ⚠同名2处 —— 朱砂墨状态快照（不可变，外部只读）。 @property spec 当前规格（钳后取值）；未发事件时为构造基线。 @property ver
- `CinnabarEvent` sealed interface，`core/host/inkcinnabar2/Inkcinnabar2Model.kt:44`，文件 90 行 —— 事件封闭集合：研磨侧发动作，朱砂规则收口在 [Inkcinnabar2Host]。 *
- `CinnabarMark` enum class，`core/host/inkcinnabar2/Inkcinnabar2Model.kt:60`，文件 90 行 —— 本包内收口标记：常规接受  越界钳制  封存  未封成功  同参幂等  空态拒入  非法输入。 *
- `CinnabarStage` enum class，`core/host/inkcinnabar2/Inkcinnabar2Model.kt:84`，文件 90 行 —— 宿主四态：Raw（未研） Ground（研成未封） Sealed（封存） Reset（已复位）。 *
- `Inkcinnabar2Stats` data class，`core/host/inkcinnabar2/Inkcinnabar2Stats.kt:14`，文件 68 行 —— 朱砂墨统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离， Host 迁移不读统计；适用条件：后续壳层接线观测打点只消
