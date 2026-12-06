# core / host/bookdetailpane 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookDetailPaneHost` class，`core/host/bookdetailpane/BookDetailPaneHost.kt:21`，文件 151 行 —— 书籍详情面板迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - [DetailEvent.DataReady] 按 key 去重
- `DetailField` data class，`core/host/bookdetailpane/BookDetailPaneModel.kt:23`，文件 87 行 —— 单条书籍详情字段。 @property key 字段标识（去重依据，重复 key 后写覆盖）。 @property value 字段原值；n
- `DetailState` data class，`core/host/bookdetailpane/BookDetailPaneModel.kt:36`，文件 87 行 —— 书籍详情面板不可变快照。 @property title 书籍标题。 @property fields 已按 key 去重后的字段表（原始值
- `DetailEvent` sealed interface，`core/host/bookdetailpane/BookDetailPaneModel.kt:44`，文件 87 行 —— 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [DetailState]。 *
- `DetailMark` enum class，`core/host/bookdetailpane/BookDetailPaneModel.kt:66`，文件 87 行 —— 事件处置标记：最近一次事件被 Host 如何收口。 *
- `DetailStage` enum class，`core/host/bookdetailpane/BookDetailPaneModel.kt:81`，文件 87 行 —— 宿主显式状态：Ready  Degraded（有 fallback 或 overwrite） Empty（无字段） Failed（数据缺失且
- `BookDetailPaneStats` data class，`core/host/bookdetailpane/BookDetailPaneStats.kt:15`，文件 37 行 —— 书籍详情面板统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - reje
