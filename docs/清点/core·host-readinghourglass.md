# core / host/readinghourglass 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinghourglassHost` class，`core/host/readinghourglass/ReadinghourglassHost.kt:22`，文件 184 行 —— 阅读沙漏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拒入  钳制  末段提示规则收口在本类，接线侧只能发事件不能就地改状
- `HourglassSpec` data class，`core/host/readinghourglass/ReadinghourglassModel.kt:14`，文件 67 行 —— 沙漏规格（不可变，外部只读）。 @property totalMin 本次阅读总时长（分钟）；≤ 0 表示未设总时长，沙漏不可用（判据①）。
- `HourglassState` data class，`core/host/readinghourglass/ReadinghourglassModel.kt:26`，文件 67 行 —— 沙漏状态快照（不可变，外部只读）。 @property spec 当前规格；未设总时长时 totalMin 为 0（判据⑥ Empty）。 
- `ReadinghourglassEvent` sealed interface，`core/host/readinghourglass/ReadinghourglassModel.kt:33`，文件 67 行 —— 事件封闭集合：沙漏侧发动作，拒入  钳制  末段提示规则收口在 [ReadinghourglassHost]。 *
- `ReadinghourglassMark` enum class，`core/host/readinghourglass/ReadinghourglassModel.kt:46`，文件 67 行 —— 本包内收口标记：常规接受  越界钳制  末段提示  空态或 Failed 拒入。 *
- `ReadinghourglassStage` enum class，`core/host/readinghourglass/ReadinghourglassModel.kt:61`，文件 67 行 —— 宿主四态：Ready  Degraded（有 clamped  nearlyOut） Empty（未设总时长） Failed。 *
- `ReadinghourglassStats` data class，`core/host/readinghourglass/ReadinghourglassStats.kt:12`，文件 34 行 —— 阅读沙漏统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
