# core / host/readingcryptoporticus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingcryptoporticusHost` class，`core/host/readingcryptoporticus/ReadingcryptoporticusHost.kt:23`，文件 258 行 —— 地下廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊长  天窗钳制、 阴凉静读折算与潮湿判定收口在本类，接线侧只能发事件
- `CryptoporticusSpec` data class，`core/host/readingcryptoporticus/ReadingcryptoporticusModel.kt:14`，文件 73 行 ⚠同名2处 —— 地下廊规格（不可变，外部只读）。 @property corridorLengthM 廊长（米），钳到 [10, 200]（判据①）。 @p
- `CryptoporticusState` data class，`core/host/readingcryptoporticus/ReadingcryptoporticusModel.kt:26`，文件 73 行 ⚠同名2处 —— 地下廊状态快照（不可变，外部只读）。 @property spec 当前规格；未设廊长时廊长恒下限 10、天窗数恒下限 0（判据⑥ Empt
- `ReadingcryptoporticusEvent` sealed interface，`core/host/readingcryptoporticus/ReadingcryptoporticusModel.kt:33`，文件 73 行 —— 事件封闭集合：地下廊发动作，廊长  天窗规则收口在 [ReadingcryptoporticusHost]。 *
- `ReadingcryptoporticusMark` enum class，`core/host/readingcryptoporticus/ReadingcryptoporticusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  潮湿  同参幂等  空态拒入  预留非有限输入进 Failed。 *
- `ReadingcryptoporticusStage` enum class，`core/host/readingcryptoporticus/ReadingcryptoporticusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  damp） Empty（未设廊长） Failed。 *
- `ReadingcryptoporticusStats` data class，`core/host/readingcryptoporticus/ReadingcryptoporticusStats.kt:12`，文件 36 行 —— 地下廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
