# core / host/readingrefectorium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingrefectoriumHost` class，`core/host/readingrefectorium/ReadingrefectoriumHost.kt:17`，文件 250 行 —— 阅读修习食堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，长桌钳制、 补给折算与拥塞判定收口在本类，接线侧只能发事件不能就
- `RefectoriumSpec` data class，`core/host/readingrefectorium/ReadingrefectoriumModel.kt:14`，文件 73 行 —— 修习食堂规格（不可变，外部只读）。 @property longTableCount 长桌数，钳到 [1, 20]（判据①）。 @prope
- `RefectoriumState` data class，`core/host/readingrefectorium/ReadingrefectoriumModel.kt:26`，文件 73 行 —— 修习食堂状态快照（不可变，外部只读）。 @property spec 当前食堂规格；未设长桌时长桌恒 0、取书口恒 0（判据⑥ Empty 
- `ReadingrefectoriumEvent` sealed interface，`core/host/readingrefectorium/ReadingrefectoriumModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读修习食堂发动作，补给折算与拥塞判定收口在 [ReadingrefectoriumHost]。 *
- `ReadingrefectoriumMark` enum class，`core/host/readingrefectorium/ReadingrefectoriumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拥塞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingrefectoriumStage` enum class，`core/host/readingrefectorium/ReadingrefectoriumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  jammed） Empty（未设长桌） Failed。 *
- `ReadingrefectoriumStats` data class，`core/host/readingrefectorium/ReadingrefectoriumStats.kt:12`，文件 36 行 —— 阅读修习食堂统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
