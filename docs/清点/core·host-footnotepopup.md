# core / host/footnotepopup 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `FootnotePopupHost` class，`core/host/footnotepopup/FootnotePopupHost.kt:24`，文件 178 行 —— 脚注弹窗状态机迁移器（纯 JVM，可单测）。 职责：接收 [PopupEvent]，依据本包冻结的迁移规则产出下一个 [PopupState
- `Footnote` data class，`core/host/footnotepopup/FootnotePopupModel.kt:17`，文件 83 行 —— 单条脚注。 @property id 脚注唯一标识；[PopupState.footnotes] 以此为键。 @property label
- `PopupState` data class，`core/host/footnotepopup/FootnotePopupModel.kt:31`，文件 83 行 —— 弹窗快照。 @property footnotes 脚注缓存：id -> 脚注；Close 不清除缓存。 @property openedI
- `PopupEvent` sealed interface，`core/host/footnotepopup/FootnotePopupModel.kt:41`，文件 83 行 —— 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
- `PopupMark` enum class，`core/host/footnotepopup/FootnotePopupModel.kt:64`，文件 83 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 打开不存在的 id；[CLAMPED] 锚点越界被钳制
- `PopupStage` enum class，`core/host/footnotepopup/FootnotePopupModel.kt:77`，文件 83 行 —— 宿主四态：必须显式落态。 [Ready] 常规；[Degraded] 曾有锚点越界钳制；[Empty] 无脚注数据；[Failed] 数据缺
- `FootnotePopupStats` data class，`core/host/footnotepopup/FootnotePopupStats.kt:10`，文件 34 行 —— 脚注弹窗统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的全部事件；拒数 = 打开不存在的 id；钳制数 = 锚点
