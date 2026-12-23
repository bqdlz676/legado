# core / host/readingtheme 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingThemeHost` class，`core/host/readingtheme/ReadingThemeHost.kt:25`，文件 213 行 —— 阅读主题状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：五种主题各有写死内置调色板；查表落空防御性回落 DAY
- `ThemeKind` enum class，`core/host/readingtheme/ReadingThemeModel.kt:8`，文件 182 行 —— 阅读主题种类：日间  夜间  纸墨  护眼  纯黑 OLED。 封闭枚举，不向外部暴露字符串解析；未知回落口径收口在 [ReadingThe
- `ThemePalette` data class，`core/host/readingtheme/ReadingThemeModel.kt:33`，文件 182 行 —— 主题调色板（不可变值对象）。 @property bg 底色 ARGB 打包整数。 @property fg 字色 ARGB 打包整数。 @
- `ThemeState` data class，`core/host/readingtheme/ReadingThemeModel.kt:47`，文件 182 行 —— 阅读主题快照（不可变，外部只读）。 @property kind 当前主题种类。 @property palette 当前生效调色板；[Re
- `ReadingThemeEvent` sealed interface，`core/host/readingtheme/ReadingThemeModel.kt:57`，文件 182 行 —— 主题事件封闭集合：视觉侧只负责把用户选择  光感读数翻译成事件，迁移规则收口在 [ReadingThemeHost]。
- `ThemeMark` enum class，`core/host/readingtheme/ReadingThemeModel.kt:76`，文件 182 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `ThemeStage` enum class，`core/host/readingtheme/ReadingThemeModel.kt:106`，文件 182 行 —— 宿主显式状态： - [Ready] 常规； - [Degraded] 出现过非法种类  低对比覆盖； - [Empty] 尚未取到任何光感读
- `ReadingThemeModel` object，`core/host/readingtheme/ReadingThemeModel.kt:116`，文件 182 行 —— 主题内置调色板表与口径常量（数值写死在本文件，不读外部资源）。
- `ReadingThemeStats` data class，`core/host/readingtheme/ReadingThemeStats.kt:17`，文件 45 行 —— 阅读主题统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
