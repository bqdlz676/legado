# core / host/scrollbeat 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ScrollBeatHost` class，`core/host/scrollbeat/ScrollBeatHost.kt:24`，文件 188 行 —— 滚动节奏状态机迁移器（纯 JVM，可单测）。 职责：接收 [BeatEvent]，依据本包冻结的迁移规则产出下一个 [BeatState] 
- `BeatState` data class，`core/host/scrollbeat/ScrollBeatModel.kt:18`，文件 72 行 —— 滚动位置快照。 @property offsetPx 当前滚动偏移（像素），钳在 [0, maxPx]。 @property velocit
- `BeatEvent` sealed interface，`core/host/scrollbeat/ScrollBeatModel.kt:28`，文件 72 行 —— 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
- `BeatMark` enum class，`core/host/scrollbeat/ScrollBeatModel.kt:51`，文件 72 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] dtMs=0 速度不更新；[CLAMPED] 偏移越界
- `BeatStage` enum class，`core/host/scrollbeat/ScrollBeatModel.kt:66`，文件 72 行 —— 宿主四态：必须显式落态。 [Ready] 常规滚动；[Degraded] 曾有越界 overscroll；[Empty] 未布局（maxPx
- `ScrollBeatStats` data class，`core/host/scrollbeat/ScrollBeatStats.kt:10`，文件 34 行 —— 滚动节奏统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的非静止 Tick 事件；拒数 = dtMs=0 速度未更
