# core / host/dynastyslider 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `DynastySliderHost` class，`core/host/dynastyslider/DynastySliderHost.kt:23`，文件 236 行 —— 朝代滑条联动状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §3 判据）： - offset 恒钳在 [0,1]，越界 mark 
- `DynastyBand` data class，`core/host/dynastyslider/DynastySliderModel.kt:16`，文件 72 行 —— 朝代带。 @property id 带唯一标识。 @property name 朝代名。 @property startYear 始年；nu
- `SliderState` data class，`core/host/dynastyslider/DynastySliderModel.kt:31`，文件 72 行 ⚠同名2处 —— 滑条状态。 @property offset 归一化位置，恒 ∈ [0,1]。 @property snappedIndex 吸附到的可选带
- `SliderEvent` sealed interface，`core/host/dynastyslider/DynastySliderModel.kt:39`，文件 72 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [DynastySliderHost]。 *
- `SliderMark` enum class，`core/host/dynastyslider/DynastySliderModel.kt:63`，文件 72 行 —— 本包内收口标记。[PLAIN] 常规；[CLAMPED] offset 越界被钳；[INVALID] 下标越界不动作； [SKIPPED] 
- `SliderStage` enum class，`core/host/dynastyslider/DynastySliderModel.kt:66`，文件 72 行 —— 宿主四态：Ready  Degraded（存在缺年份带） Empty（零带） Failed（携带 reason）。 *
- `DynastySliderStats` data class，`core/host/dynastyslider/DynastySliderStats.kt:11`，文件 37 行 —— 朝代滑条统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；被拒数  隐式关闭数本包语义下恒为 0， 保
