# core / host/papergrain 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `PaperGrainHost` class，`core/host/papergrain/PaperGrainHost.kt:22`，文件 245 行 —— 宣纸纤维纹理状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一规则全部 收口在本类，接线侧只能发事件不能就地改状态；适用条
- `GrainSpec` data class，`core/host/papergrain/PaperGrainModel.kt:16`，文件 79 行 ⚠同名2处 —— 纸张规格（归一化之后不可变，外部只读）。 @property scale 视图缩放倍率，钳到 [0.5, 3.0]（判据②）。 @prope
- `GrainState` data class，`core/host/papergrain/PaperGrainModel.kt:29`，文件 79 行 ⚠同名2处 —— 宣纸纹理状态快照（不可变，外部只读）。 @property spec 归一化之后的规格。 @property grainVisible 颗粒
- `PaperGrainEvent` sealed interface，`core/host/papergrain/PaperGrainModel.kt:36`，文件 79 行 —— 事件封闭集合：纹理调度侧发动作，归一与降级规则收口在 [PaperGrainHost]。 *
- `GrainMark` enum class，`core/host/papergrain/PaperGrainModel.kt:52`，文件 79 行 —— 本包内收口标记：常规接受  纸张非法  越界钳制  密度封顶  放大抑制  空态拒入。 *
- `GrainStage` enum class，`core/host/papergrain/PaperGrainModel.kt:73`，文件 79 行 —— 宿主四态：Ready  Degraded（有 invalid  clamped  saturated  suppressed） Empty（
- `PaperGrainStats` data class，`core/host/papergrain/PaperGrainStats.kt:12`，文件 38 行 —— 宣纸纤维纹理统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
