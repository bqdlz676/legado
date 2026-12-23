# core / host/themepresets 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ThemePresetsHost` class，`core/host/themepresets/ThemePresetsHost.kt:25`，文件 203 行 —— 主题预设面板状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 内置预设不可删除，`DeleteCustom` 命中 bu
- `PresetItem` data class，`core/host/themepresets/ThemePresetsModel.kt:35`，文件 100 行 —— 一条主题预设。 @property id 预设稳定标识，内置与自定义均须唯一。 @property name 展示名，重名时由 Host 追
- `PresetsState` data class，`core/host/themepresets/ThemePresetsModel.kt:50`，文件 100 行 —— 预设面板快照（不可变，外部只读）。 @property items 全部预设（内置在前，自定义在后）。 @property appliedI
- `ThemePresetsEvent` sealed interface，`core/host/themepresets/ThemePresetsModel.kt:57`，文件 100 行 —— 预设面板事件封闭集合：迁移规则收口在 [ThemePresetsHost]。 *
- `ThemePresetsMark` enum class，`core/host/themepresets/ThemePresetsModel.kt:76`，文件 100 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `ThemePresetsStage` enum class，`core/host/themepresets/ThemePresetsModel.kt:94`，文件 100 行 —— 宿主显式状态。 [Ready] 常规；[Degraded] 发生过改名或对比不足；[Empty] 无预设；[Failed] 输入非法。
- `ThemePresetsStats` data class，`core/host/themepresets/ThemePresetsStats.kt:13`，文件 33 行 —— 主题预设统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
