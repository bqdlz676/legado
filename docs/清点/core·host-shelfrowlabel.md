# core / host/shelfrowlabel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfRowLabelHost` class，`core/host/shelfrowlabel/ShelfRowLabelHost.kt:26`，文件 187 行 —— 书架行标状态机迁移器（纯 JVM，可单测）。 职责：接收 [ShelfRowLabelEvent]，依据本包冻结的迁移规则产出下一个 [Ro
- `RowLabel` data class，`core/host/shelfrowlabel/ShelfRowLabelModel.kt:13`，文件 70 行 —— 单行标签：row 为所在行号，text 为分组名（空白兜底为「其他」），collapsed 为折叠态。
- `RowLabelState` data class，`core/host/shelfrowlabel/ShelfRowLabelModel.kt:22`，文件 70 行 —— 行标快照：labels 按 row 升序排列，visibleRows 为当前可见行数（钳在 [1, 200]）。
- `ShelfRowLabelEvent` sealed interface，`core/host/shelfrowlabel/ShelfRowLabelModel.kt:30`，文件 70 行 —— 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
- `LabelMark` enum class，`core/host/shelfrowlabel/ShelfRowLabelModel.kt:50`，文件 70 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[DROPPED] 负行号丢弃；[DEDUPED] 同行重复保留先到者； [
- `LabelStage` enum class，`core/host/shelfrowlabel/ShelfRowLabelModel.kt:64`，文件 70 行 —— 宿主四态：[Ready] 常规；[Degraded] 曾有 dropped  deduped  filled  forcedOpen  cl
- `ShelfRowLabelStats` data class，`core/host/shelfrowlabel/ShelfRowLabelStats.kt:11`，文件 37 行 —— 书架行标统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的事件总数；droppedCount = 负行
