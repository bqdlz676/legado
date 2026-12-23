# core / host/readinggarderobe 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinggarderobeHost` class，`core/host/readinggarderobe/ReadinggarderobeHost.kt:17`，文件 246 行 —— 阅读更衣前室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挂位钳制、 入室从容折算与潮闷判定收口在本类，接线侧只能发事件不
- `GarderobeSpec` data class，`core/host/readinggarderobe/ReadinggarderobeModel.kt:14`，文件 73 行 —— 更衣前室规格（不可变，外部只读）。 @property pegCount 挂位数，钳到 [4, 40]（判据①）。 @property de
- `GarderobeState` data class，`core/host/readinggarderobe/ReadinggarderobeModel.kt:26`，文件 73 行 —— 更衣前室状态快照（不可变，外部只读）。 @property spec 当前前室规格；未设挂位时挂位恒 0、除湿率 0（判据⑥ Empty 口
- `ReadinggarderobeEvent` sealed interface，`core/host/readinggarderobe/ReadinggarderobeModel.kt:33`，文件 73 行 —— 事件封闭集合：更衣前室发动作，前室规则收口在 [ReadinggarderobeHost]。 *
- `ReadinggarderobeMark` enum class，`core/host/readinggarderobe/ReadinggarderobeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  潮闷  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadinggarderobeStage` enum class，`core/host/readinggarderobe/ReadinggarderobeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  muggy） Empty（未设挂位） Failed。 *
- `ReadinggarderobeStats` data class，`core/host/readinggarderobe/ReadinggarderobeStats.kt:12`，文件 36 行 —— 阅读更衣前室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
