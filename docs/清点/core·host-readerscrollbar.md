# core / host/readerscrollbar 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReaderScrollbarHost` class，`core/host/readerscrollbar/ReaderScrollbarHost.kt:23`，文件 200 行 —— 阅读器滚动条状态机迁移器（纯 JVM，可单测）。 职责：接收 [ScrollbarEvent]，依据本包冻结的迁移规则产出下一个 [Scro
- `ScrollbarState` data class，`core/host/readerscrollbar/ReaderScrollbarModel.kt:19`，文件 74 行 —— 滚动位置与拖动快照。 @property contentHeight 内容总高度（像素）；未测量为 0。 @property viewpor
- `ScrollbarEvent` sealed interface，`core/host/readerscrollbar/ReaderScrollbarModel.kt:30`，文件 74 行 —— 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
- `ScrollbarMark` enum class，`core/host/readerscrollbar/ReaderScrollbarModel.kt:55`，文件 74 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 拖动中滚动  未测量被驳回；[CLAMPED] 偏移越
- `ScrollbarStage` enum class，`core/host/readerscrollbar/ReaderScrollbarModel.kt:68`，文件 74 行 —— 宿主四态：必须显式落态。 [Ready] 常规滚动；[Degraded] 曾有越界钳制或除零防护；[Empty] 未测量； [Failed]
- `ReaderScrollbarStats` data class，`core/host/readerscrollbar/ReaderScrollbarStats.kt:10`，文件 32 行 —— 滚动条统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的全部事件；拒数 = 拖动中滚动  未测量拖动等被驳回； 钳
