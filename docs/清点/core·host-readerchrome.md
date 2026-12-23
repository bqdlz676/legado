# core / host/readerchrome 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReaderChromeHost` class，`core/host/readerchrome/ReaderChromeHost.kt:21`，文件 207 行 —— 阅读页顶底栏显隐状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 顶、底栏各自独立记录显隐；[ChromeEvent.T
- `ChromeState` data class，`core/host/readerchrome/ReaderChromeModel.kt:19`，文件 88 行 —— 栏位显隐快照（不可变，外部只读）。 @property topVisible 顶栏是否可见。 @property bottomVisible
- `ChromeEvent` sealed interface，`core/host/readerchrome/ReaderChromeModel.kt:27`，文件 88 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [ReaderChromeHost]。 *
- `ChromeMark` enum class，`core/host/readerchrome/ReaderChromeModel.kt:54`，文件 88 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `ChromeStage` enum class，`core/host/readerchrome/ReaderChromeModel.kt:82`，文件 88 行 —— 宿主显式状态。 - [Ready] 常规； - [Degraded] 有排期被顺延； - [Empty] 未初始化（尚未收到任何有效事件）；
- `ReaderChromeStats` data class，`core/host/readerchrome/ReaderChromeStats.kt:11`，文件 39 行 —— 阅读页栏位显隐统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 压制期内被拒收的显隐动作； 
