# core / host/pageslider 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `PageSliderHost` class，`core/host/pageslider/PageSliderHost.kt:18`，文件 210 行 —— 页码滑条状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 区间必须 min ≥ 0 且 max > min，否则回落 0
- `SliderState` data class，`core/host/pageslider/PageSliderModel.kt:17`，文件 66 行 ⚠同名2处 —— 滑条快照（不可变，外部只读）。 @property value 当前对齐后的取值，恒 ∈ [min, max]。 @property min
- `PageSliderEvent` sealed interface，`core/host/pageslider/PageSliderModel.kt:26`，文件 66 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [PageSliderHost]。 *
- `PageSliderMark` enum class，`core/host/pageslider/PageSliderModel.kt:51`，文件 66 行 —— 本包内收口标记。[PLAIN] 常规；[INVALID] 区间或步长非法被回落；[CLAMPED] 取值越界被钳； [SNAPPED] 取值
- `PageSliderStage` enum class，`core/host/pageslider/PageSliderModel.kt:60`，文件 66 行 —— 宿主四态：Ready  Degraded（存在 invalid  snapped  clamped） Empty（未设范围） Failed（
- `PageSliderStats` data class，`core/host/pageslider/PageSliderStats.kt:10`，文件 32 行 —— 页码滑条统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 边界步进  拖拽中步进  无方向步
