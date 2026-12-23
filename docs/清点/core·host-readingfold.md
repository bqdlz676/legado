# core / host/readingfold 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingfoldHost` class，`core/host/readingfold/ReadingfoldHost.kt:23`，文件 210 行 —— 折页阅读状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① folds 钳到 [1, 4]，越界计 clamped。 
- `FoldSpec` data class，`core/host/readingfold/ReadingfoldModel.kt:14`，文件 75 行 ⚠同名2处 —— 折页规格（不可变，外部只读）。 @property folds 折位数，钳到 [1, 4]（判据①）。 @property linesPer
- `FoldState` data class，`core/host/readingfold/ReadingfoldModel.kt:26`，文件 75 行 ⚠同名2处 —— 折页状态快照（不可变，外部只读）。 @property spec 归一化之后的折页规格。 @property leftLines 左栏行数。
- `ReadingfoldEvent` sealed interface，`core/host/readingfold/ReadingfoldModel.kt:33`，文件 75 行 —— 事件封闭集合：设折位数、设总行数、翻折交换左右、复位；迁移收口在 [ReadingfoldHost]。 *
- `ReadingfoldMark` enum class，`core/host/readingfold/ReadingfoldModel.kt:48`，文件 75 行 —— 处置标记：常规接受  折位钳制  拒入  左右交换  行数重映射  非法输入。 *
- `ReadingfoldStage` enum class，`core/host/readingfold/ReadingfoldModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded(有 clampedremapped)  Empty(未设总行数)  Failed。 *
- `ReadingfoldStats` data class，`core/host/readingfold/ReadingfoldStats.kt:12`，文件 38 行 —— 折页阅读统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
