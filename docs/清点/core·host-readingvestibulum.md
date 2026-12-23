# core / host/readingvestibulum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingvestibulumHost` class，`core/host/readingvestibulum/ReadingvestibulumHost.kt:23`，文件 258 行 —— 阅读前厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，门洞  影壁钳制、 过渡缓冲折算与穿堂风判定收口在本类，接线侧只能发
- `VestibulumSpec` data class，`core/host/readingvestibulum/ReadingvestibulumModel.kt:16`，文件 76 行 —— 前厅规格（不可变，外部只读）。 @property doorWidthMm 门洞宽度（毫米），钳到 [600, 3600]，越界计 clam
- `VestibulumState` data class，`core/host/readingvestibulum/ReadingvestibulumModel.kt:28`，文件 76 行 —— 前厅状态快照（不可变，外部只读）。 @property spec 当前门洞宽度与影壁数；未设门洞时为 Empty（判据⑥）。 @proper
- `ReadingvestibulumEvent` sealed interface，`core/host/readingvestibulum/ReadingvestibulumModel.kt:35`，文件 76 行 —— 事件封闭集合：设门洞宽度  设影壁数  复位；钳制、穿堂风与幂等规则收口在 [ReadingvestibulumHost]。 *
- `ReadingvestibulumMark` enum class，`core/host/readingvestibulum/ReadingvestibulumModel.kt:48`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  穿堂风  同参幂等  空态拒入  预留非有限输入进 Failed。 *
- `ReadingvestibulumStage` enum class，`core/host/readingvestibulum/ReadingvestibulumModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  draft） Empty（未设门洞） Failed。 *
- `ReadingvestibulumStats` data class，`core/host/readingvestibulum/ReadingvestibulumStats.kt:12`，文件 36 行 —— 阅读前厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
