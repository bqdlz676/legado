# core / host/bookplateframe 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookplateframeHost` class，`core/host/bookplateframe/BookplateframeHost.kt:24`，文件 160 行 —— 书票框状态机迁移器（纯 JVM，可单测）。 职责：接收 [BookplateframeEvent]，依据本包冻结的迁移规则产出下一个 [Fr
- `FrameSpec` data class，`core/host/bookplateframe/BookplateframeModel.kt:16`，文件 73 行 —— 画幅规格快照（不可变，外部只读）。 @property widthMm 画幅宽度（毫米）；未设尺寸时为 0。 @property heigh
- `FrameState` data class，`core/host/bookplateframe/BookplateframeModel.kt:29`，文件 73 行 —— 书票框状态快照（不可变，外部只读）。 @property spec 当前画幅规格；未设尺寸时长宽与内边距均为 0。 @property as
- `BookplateframeEvent` sealed interface，`core/host/bookplateframe/BookplateframeModel.kt:36`，文件 73 行 —— 事件封闭集合：视觉侧只发事件，钳制  极端判定  重钳规则收口在 [BookplateframeHost]。 *
- `BookplateframeMark` enum class，`core/host/bookplateframe/BookplateframeModel.kt:49`，文件 73 行 —— 本包内收口标记：常规接受  长宽比钳制  极端长宽比  尺寸变化后内边距重钳  非法输入拒入。 *
- `BookplateframeStage` enum class，`core/host/bookplateframe/BookplateframeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  extreme  reclamped） Empty（未设尺寸） Failed
- `BookplateframeStats` data class，`core/host/bookplateframe/BookplateframeStats.kt:10`，文件 32 行 —— 书票框统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非法
