# core / host/searchinput 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `SearchInputHost` class，`core/host/searchinput/SearchInputHost.kt:20`，文件 177 行 —— 搜索输入与防抖状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - [QueryState.raw] 保留原文（含首
- `QueryState` data class，`core/host/searchinput/SearchInputModel.kt:16`，文件 64 行 —— 当前输入快照（不可变，外部只读）。 @property raw 原始串，保留首尾空白与组合态原文，不做修剪。 @property trimm
- `InputEvent` sealed interface，`core/host/searchinput/SearchInputModel.kt:24`，文件 64 行 —— 输入链封闭事件集合：视觉侧发动作，收口规则落在 [SearchInputHost]。 *
- `InputMark` enum class，`core/host/searchinput/SearchInputModel.kt:50`，文件 64 行 —— 本包内收口标记。 [PLAIN] 常规更新； [SUBMITTED] 提交被接受； [REJECTED] 提交被拒（空串或组合态拦截）； [
- `InputStage` enum class，`core/host/searchinput/SearchInputModel.kt:59`，文件 64 行 —— 宿主三态：[Ready] 就绪；[Degraded] 历史词损坏已跳过；[Empty] 无历史且无输入。 *
- `SearchInputStats` data class，`core/host/searchinput/SearchInputStats.kt:10`，文件 34 行 —— 搜索输入统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 提交被拒（空串  组合态拦截）； 
