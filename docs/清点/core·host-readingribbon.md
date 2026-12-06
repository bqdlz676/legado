# core / host/readingribbon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ReadingribbonHost` class，`core/host/readingribbon/ReadingribbonHost.kt:21`，文件 183 行 —— 丝带书签状态机迁移器（纯 JVM，可单测）：事件进、不可变快照出；几何归一收口在本类，不读系统时钟。 迁移要点（对应派单判据）： - 判据①
- `RibbonSpec` data class，`core/host/readingribbon/ReadingribbonModel.kt:12`，文件 57 行 ⚠同名2处 —— 丝带几何规格：[progress] ∈ [0,1] 为阅读进度落点；[lengthDp] 为垂带长度（dp）； [knot] 为打结位置（相
- `RibbonState` data class，`core/host/readingribbon/ReadingribbonModel.kt:21`，文件 57 行 —— 丝带状态快照：[spec] 为几何规格，[colorKind] 为丝带配色名；不可变，外部只读。
- `RibbonEvent` sealed interface，`core/host/readingribbon/ReadingribbonModel.kt:27`，文件 57 行 —— 事件封闭集合：阅读页发动作，几何归一收口在 [ReadingribbonHost]。 *
- `RibbonMark` enum class，`core/host/readingribbon/ReadingribbonModel.kt:43`，文件 57 行 —— 本包内收口标记。 [PLAIN] 常规接受；[REJECTED] 进度回退被拒；[CLAMPED] 进度  带长  打结被钳在边界； [IN
- `RibbonStage` enum class，`core/host/readingribbon/ReadingribbonModel.kt:51`，文件 57 行 —— 宿主四态：Ready  Degraded（有 clampedinvalid） Empty（未设进度） Failed（非有限浮点）。 *
- `ReadingribbonStats` data class，`core/host/readingribbon/ReadingribbonStats.kt:11`，文件 33 行 —— 丝带书签统计只读快照（累计计数，不参与状态判定）；data class 由编译器生成 copyequalshashCodetoString，
