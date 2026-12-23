# core / host/readingschola 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingscholaHost` class，`core/host/readingschola/ReadingscholaHost.kt:23`，文件 254 行 —— 学园状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，讲席  轮次钳制、 秩序折算与嘈杂判定收口在本类，接线侧只能发事件不能就
- `ScholaSpec` data class，`core/host/readingschola/ReadingscholaModel.kt:14`，文件 73 行 —— 学园规格（不可变，外部只读）。 @property lecterns 讲席数，钳到 [1, 60]（判据①）。 @property swee
- `ScholaState` data class，`core/host/readingschola/ReadingscholaModel.kt:26`，文件 73 行 —— 学园状态快照（不可变，外部只读）。 @property spec 当前学园规格；未设讲席时数恒 1、轮次恒 0（判据⑥ Empty 口径）。
- `ReadingscholaEvent` sealed interface，`core/host/readingschola/ReadingscholaModel.kt:33`，文件 73 行 —— 事件封闭集合：学园发动作，研读规则收口在 [ReadingscholaHost]。 *
- `ReadingscholaMark` enum class，`core/host/readingschola/ReadingscholaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  嘈杂  同参幂等  空态拒入  非有限输入进 Failed（预留）。 *
- `ReadingscholaStage` enum class，`core/host/readingschola/ReadingscholaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  noisy） Empty（未设讲席） Failed。 *
- `ReadingscholaStats` data class，`core/host/readingschola/ReadingscholaStats.kt:12`，文件 36 行 —— 学园统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
