# core / host/readingcloister 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcloisterHost` class，`core/host/readingcloister/ReadingcloisterHost.kt:24`，文件 244 行 —— 阅读回廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，静谧度折算与 嘈杂判定、钳制回落规则收口在本类，接线侧只能发事件不能
- `CloisterSpec` data class，`core/host/readingcloister/ReadingcloisterModel.kt:15`，文件 75 行 —— 阅读回廊规格（不可变，外部只读）。 @property corridorWidthDp 廊宽（dp），钳到 [600,2400]，越界计 c
- `CloisterState` data class，`core/host/readingcloister/ReadingcloisterModel.kt:27`，文件 75 行 —— 阅读回廊状态快照（不可变，外部只读）。 @property spec 当前廊宽与柱距；未设廊宽时为 Empty（判据⑥）。 @propert
- `ReadingcloisterEvent` sealed interface，`core/host/readingcloister/ReadingcloisterModel.kt:34`，文件 75 行 —— 事件封闭集合：设廊宽  设柱距  复位；钳制、嘈杂与幂等规则收口在 [ReadingcloisterHost]。 *
- `ReadingcloisterMark` enum class，`core/host/readingcloister/ReadingcloisterModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  廊宽或柱距钳制  嘈杂触发  连续相同幂等  拒入  非法输入。 *
- `ReadingcloisterStage` enum class，`core/host/readingcloister/ReadingcloisterModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  noisy） Empty（未设廊宽） Failed。 *
- `ReadingcloisterStats` data class，`core/host/readingcloister/ReadingcloisterStats.kt:13`，文件 39 行 —— 阅读回廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
