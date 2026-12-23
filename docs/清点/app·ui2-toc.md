# app / ui2/toc 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 2 个。

- `TocMotion` object，`ui2/toc/skeleton/TocMotion.kt:15`，文件 27 行 —— 目录列表入场动效预算：每行按序号错峰入场。 延迟 = 序号 × 20ms，上限 200ms，避免长目录尾部等太久； 透明度淡入叠加纵向轻抬（
- `ChapterNode` data class，`ui2/toc/state/ChapterNode.kt:12`，文件 55 行 ⚠同名2处 —— 目录树节点：卷（[isVolume] = true）是容器，其下挂章；章是叶子，[charCount] 为本章字数。 @property i
- `SortMode` enum class，`ui2/toc/state/TocSort.kt:4`，文件 20 行 ⚠同名2处 —— 目录排序口径：正序（按阅读序号） 倒序  按字数。 *
- `TocUiState` sealed interface，`ui2/toc/state/TocUiState.kt:8`，文件 36 行 —— 目录页四态契约：加载中  就绪  空  失败。 四态各有可见内容——空态给引导文案，失败态带原因与重试标记，加载中由骨架兜底，不留空白页。 
