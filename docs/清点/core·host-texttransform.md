# core / host/texttransform 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `TextTransformHost` class，`core/host/texttransform/TextTransformHost.kt:25`，文件 179 行 —— 文本变换面板状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 繁简只查包内 20 条常用字表，未命中汉字原样保留（判据①
- `TransformKind` enum class，`core/host/texttransform/TextTransformModel.kt:22`，文件 126 行 —— 变换种类。
- `TransformState` data class，`core/host/texttransform/TextTransformModel.kt:49`，文件 126 行 —— 文本变换快照（不可变，外部只读）。 @property original 载入的原文。 @property current 当前变换结果。 
- `TextTransformEvent` sealed interface，`core/host/texttransform/TextTransformModel.kt:56`，文件 126 行 —— 文本变换事件封闭集合：迁移规则收口在 [TextTransformHost]。 *
- `TextTransformMark` enum class，`core/host/texttransform/TextTransformModel.kt:72`，文件 126 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `TextTransformStage` enum class，`core/host/texttransform/TextTransformModel.kt:90`，文件 126 行 —— 宿主显式状态。 [Ready] 常规；[Degraded] 有未命中字符；[Empty] 原文为空；[Failed] 输入非法。
- `TextTransformStats` data class，`core/host/texttransform/TextTransformStats.kt:13`，文件 33 行 —— 文本变换统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
