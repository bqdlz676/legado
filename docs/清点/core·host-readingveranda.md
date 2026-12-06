# core / host/readingveranda 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingverandaHost` class，`core/host/readingveranda/ReadingverandaHost.kt:24`，文件 234 行 —— 阅读游廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挡风度折算与 避风判定、钳制回落规则收口在本类，接线侧只能发事件不能
- `VerandaSpec` data class，`core/host/readingveranda/ReadingverandaModel.kt:15`，文件 75 行 —— 阅读游廊规格（不可变，外部只读）。 @property verandaDepthDp 廊深（dp），钳到 [400,1600]，越界计 cl
- `VerandaState` data class，`core/host/readingveranda/ReadingverandaModel.kt:27`，文件 75 行 —— 阅读游廊状态快照（不可变，外部只读）。 @property spec 当前廊深与栏杆高；未设廊深时为 Empty（判据⑥）。 @proper
- `ReadingverandaEvent` sealed interface，`core/host/readingveranda/ReadingverandaModel.kt:34`，文件 75 行 —— 事件封闭集合：设廊深  设栏杆高  复位；钳制、避风与幂等规则收口在 [ReadingverandaHost]。 *
- `ReadingverandaMark` enum class，`core/host/readingveranda/ReadingverandaModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  廊深或栏杆高钳制  避风触发  连续相同幂等  拒入  非法输入。 *
- `ReadingverandaStage` enum class，`core/host/readingveranda/ReadingverandaModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  sheltered） Empty（未设廊深） Failed。 *
- `ReadingverandaStats` data class，`core/host/readingveranda/ReadingverandaStats.kt:13`，文件 39 行 —— 阅读游廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
