# core / host/selectionmenu 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `SelectionMenuHost` class，`core/host/selectionmenu/SelectionMenuHost.kt:25`，文件 173 行 —— 选词菜单状态机迁移器（纯 JVM，可单测）。 职责：接收 [SelectionEvent]，依据本包冻结的迁移规则产出下一个 [MenuSt
- `MenuAction` enum class，`core/host/selectionmenu/SelectionMenuModel.kt:13`，文件 90 行 —— 菜单动作项：复制  高亮  批注  分享  搜索。 *
- `Selection` data class，`core/host/selectionmenu/SelectionMenuModel.kt:29`，文件 90 行 ⚠同名2处 —— 选中片段快照。 @property text 原始选中文本；Host 入库前首尾 trim，trim 后为空则不弹菜单。 @property
- `MenuState` data class，`core/host/selectionmenu/SelectionMenuModel.kt:39`，文件 90 行 —— 菜单状态快照：当前选中片段（无选中为 null） 菜单是否可见  当前可用动作有序列表。
- `SelectionEvent` sealed interface，`core/host/selectionmenu/SelectionMenuModel.kt:48`，文件 90 行 —— 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
- `Mark` enum class，`core/host/selectionmenu/SelectionMenuModel.kt:70`，文件 90 行 ⚠同名4处 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 空文本  不可用动作被拒；[DEDUP] 同文本同区间
- `SelectionStage` enum class，`core/host/selectionmenu/SelectionMenuModel.kt:84`，文件 90 行 —— 宿主四态：必须显式落态，禁止用 null 代替状态。 [Ready] 常规选中；[Degraded] 本次选中伴随端点交换或菜单翻转； [E
- `SelectionMenuStats` data class，`core/host/selectionmenu/SelectionMenuStats.kt:10`，文件 32 行 —— 选词菜单统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 空文本选中或点了不可用动作； 去重
