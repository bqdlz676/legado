# core / host/fontlistpane 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `FontListPaneHost` class，`core/host/fontlistpane/FontListPaneHost.kt:23`，文件 159 行 —— 字体列表面板状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 筛选词对家族名大小写不敏感包含匹配，空词不过滤（判据①）；
- `FontItem` data class，`core/host/fontlistpane/FontListPaneModel.kt:27`，文件 94 行 ⚠同名2处 —— 一条字体条目。 @property family 字体家族名，列表内唯一。 @property path 字体文件路径（仅记录，Host 不
- `FontListState` data class，`core/host/fontlistpane/FontListPaneModel.kt:41`，文件 94 行 —— 字体列表快照（不可变，外部只读）。 @property items 全部字体条目（含已标记缺失者）。 @property filter 当前
- `FontListPaneEvent` sealed interface，`core/host/fontlistpane/FontListPaneModel.kt:48`，文件 94 行 —— 字体列表面板事件封闭集合：迁移规则收口在 [FontListPaneHost]。 *
- `FontListPaneMark` enum class，`core/host/fontlistpane/FontListPaneModel.kt:67`，文件 94 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `FontListPaneStage` enum class，`core/host/fontlistpane/FontListPaneModel.kt:88`，文件 94 行 —— 宿主显式状态。 [Ready] 常规；[Degraded] 发生过缺失标记或非法尺寸；[Empty] 无字体；[Failed] 输入非法。
- `FontListPaneStats` data class，`core/host/fontlistpane/FontListPaneStats.kt:14`，文件 36 行 —— 字体列表统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
