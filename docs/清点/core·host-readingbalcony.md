# core / host/readingbalcony 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingbalconyHost` class，`core/host/readingbalcony/ReadingbalconyHost.kt:24`，文件 233 行 —— 阅读阳台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，采光量折算与 安全判定、钳制回落规则收口在本类，接线侧只能发事件不能
- `BalconySpec` data class，`core/host/readingbalcony/ReadingbalconyModel.kt:15`，文件 75 行 —— 阅读阳台规格（不可变，外部只读）。 @property cantileverDp 出挑深度（dp），钳到 [0,800]，越界计 clamp
- `BalconyState` data class，`core/host/readingbalcony/ReadingbalconyModel.kt:27`，文件 75 行 —— 阅读阳台状态快照（不可变，外部只读）。 @property spec 当前出挑深度与栏高；未设出挑时为 Empty（判据⑥）。 @prope
- `ReadingbalconyEvent` sealed interface，`core/host/readingbalcony/ReadingbalconyModel.kt:34`，文件 75 行 —— 事件封闭集合：设出挑深度  设栏高  复位；钳制、安全与幂等规则收口在 [ReadingbalconyHost]。 *
- `ReadingbalconyMark` enum class，`core/host/readingbalcony/ReadingbalconyModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  出挑或栏高钳制  不安全触发  连续相同幂等  拒入  非法输入。 *
- `ReadingbalconyStage` enum class，`core/host/readingbalcony/ReadingbalconyModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  unsafe） Empty（未设出挑） Failed。 *
- `ReadingbalconyStats` data class，`core/host/readingbalcony/ReadingbalconyStats.kt:13`，文件 39 行 —— 阅读阳台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
