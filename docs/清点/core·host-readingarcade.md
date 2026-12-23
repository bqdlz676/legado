# core / host/readingarcade 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingarcadeHost` class，`core/host/readingarcade/ReadingarcadeHost.kt:25`，文件 236 行 —— 阅读拱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，明暗比折算与 压抑判定、钳制回落规则收口在本类，接线侧只能发事件不能
- `ArcadeSpec` data class，`core/host/readingarcade/ReadingarcadeModel.kt:15`，文件 75 行 —— 阅读拱廊规格（不可变，外部只读）。 @property archHeightDp 拱高（dp），钳到 [400,1600]，越界计 clam
- `ArcadeState` data class，`core/host/readingarcade/ReadingarcadeModel.kt:27`，文件 75 行 —— 阅读拱廊状态快照（不可变，外部只读）。 @property spec 当前拱高与跨宽；未设拱高时为 Empty（判据⑥）。 @propert
- `ReadingarcadeEvent` sealed interface，`core/host/readingarcade/ReadingarcadeModel.kt:34`，文件 75 行 —— 事件封闭集合：设拱高  设跨宽  复位；钳制、压抑与幂等规则收口在 [ReadingarcadeHost]。 *
- `ReadingarcadeMark` enum class，`core/host/readingarcade/ReadingarcadeModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  拱高或跨宽钳制  压抑触发  连续相同幂等  拒入  非法输入。 *
- `ReadingarcadeStage` enum class，`core/host/readingarcade/ReadingarcadeModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  oppressive） Empty（未设拱高） Failed。 *
- `ReadingarcadeStats` data class，`core/host/readingarcade/ReadingarcadeStats.kt:13`，文件 39 行 —— 阅读拱廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
