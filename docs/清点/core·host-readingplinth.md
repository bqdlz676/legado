# core / host/readingplinth 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingplinthHost` class，`core/host/readingplinth/ReadingplinthHost.kt:23`，文件 239 行 —— 读台座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，重心偏移  配重公式与钳制回落规则收口在本类，接线侧只能发事件不能就地
- `PlinthSpec` data class，`core/host/readingplinth/ReadingplinthModel.kt:15`，文件 75 行 ⚠同名3处 —— 读台座规格（不可变，外部只读）。 @property tiltDeg 支架倾角（度），钳到 [0,60]，越界计 clamped（判据①）。
- `PlinthState` data class，`core/host/readingplinth/ReadingplinthModel.kt:27`，文件 75 行 ⚠同名3处 —— 读台座状态快照（不可变，外部只读）。 @property spec 当前倾角与书厚；未设倾角时为 Empty（判据⑥）。 @property
- `ReadingplinthEvent` sealed interface，`core/host/readingplinth/ReadingplinthModel.kt:34`，文件 75 行 —— 事件封闭集合：设倾角  设书厚  复位；钳制、配重与幂等规则收口在 [ReadingplinthHost]。 *
- `ReadingplinthMark` enum class，`core/host/readingplinth/ReadingplinthModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  倾角或书厚钳制  配重触发  连续相同幂等  拒入  非法输入。 *
- `ReadingplinthStage` enum class，`core/host/readingplinth/ReadingplinthModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  needWeight） Empty（未设倾角） Failed。 *
- `ReadingplinthStats` data class，`core/host/readingplinth/ReadingplinthStats.kt:13`，文件 39 行 —— 读台座统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
