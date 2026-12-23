# core / host/scrollshadow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ScrollShadowHost` class，`core/host/scrollshadow/ScrollShadowHost.kt:25`，文件 155 行 —— 滚动投影状态机迁移器（纯 JVM，可单测）。 职责：接收 [ScrollShadowEvent]，依据本包冻结的迁移规则产出下一个 [Scr
- `ShadowEdge` data class，`core/host/scrollshadow/ScrollShadowModel.kt:13`，文件 67 行 —— 双边阴影强度：top 为顶部投影，bottom 为底部投影，取值均在 [0,1]。
- `ScrollState` data class，`core/host/scrollshadow/ScrollShadowModel.kt:22`，文件 67 行 —— 滚动快照：offset 为当前偏移（钳在 [0, maxOffset]），maxOffset 为可滚范围上限， edge 为按当前位置算出的
- `ScrollShadowEvent` sealed interface，`core/host/scrollshadow/ScrollShadowModel.kt:31`，文件 67 行 —— 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
- `ShadowMark` enum class，`core/host/scrollshadow/ScrollShadowModel.kt:50`，文件 67 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 未设 max 时滚动被拒；[CLAMPED] 偏移越界
- `ShadowStage` enum class，`core/host/scrollshadow/ScrollShadowModel.kt:61`，文件 67 行 —— 宿主四态：[Ready] 常规；[Degraded] 曾有 clamped  remapped； [Empty] 未设 max；[Faile
- `ScrollShadowStats` data class，`core/host/scrollshadow/ScrollShadowStats.kt:10`，文件 30 行 —— 滚动投影统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的事件总数；rejectedCount = 未
