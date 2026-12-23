# core / host/readingcubiculum2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `CubiculumSpec` data class，`core/host/readingcubiculum2/CubiculumModel.kt:14`，文件 80 行 ⚠同名2处 —— 卧读间规格（不可变，外部只读）。 @property cotCount 榻位数，构造时校验 ∈ [1, 20]（判据①）。 @propert
- `CubiculumState` data class，`core/host/readingcubiculum2/CubiculumModel.kt:32`，文件 80 行 ⚠同名2处 —— 卧读间状态快照（不可变，外部只读）。 @property spec 当前规格。 @property sleepers 在卧人数，∈ [0, 
- `CubiculumEvent` sealed class，`core/host/readingcubiculum2/CubiculumModel.kt:40`，文件 80 行 —— 事件封闭集合：卧读间发动作，入住  离开  调光  复位规则收口在 [Readingcubiculum2Host]。 *
- `CubiculumMark` enum class，`core/host/readingcubiculum2/CubiculumModel.kt:56`，文件 80 行 —— 本包内收口标记：常规接受  越界钳制  满员达成  同参幂等  非有限输入进 INVALID。 *
- `CubiculumStage` enum class，`core/host/readingcubiculum2/CubiculumModel.kt:74`，文件 80 行 —— 宿主四态：Vacant（空房） Resting（有人卧读） Full（满员） Closed（已复位）。 *
- `Readingcubiculum2Host` class，`core/host/readingcubiculum2/Readingcubiculum2Host.kt:16`，文件 179 行 —— 阅览室卧读间状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，入住  离开封顶落地、 暗度折算与满员判定收口在本类，接线侧只能
- `Readingcubiculum2Stats` data class，`core/host/readingcubiculum2/Readingcubiculum2Stats.kt:12`，文件 64 行 —— 卧读间统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
