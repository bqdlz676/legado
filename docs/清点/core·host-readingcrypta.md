# core / host/readingcrypta 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcryptaHost` class，`core/host/readingcrypta/ReadingcryptaHost.kt:27`，文件 258 行 —— 阅读地窖状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拱跨与柱距钳制、 幽深折算与渗水判定收口在本类，接线侧只能发事件不能
- `CryptaSpec` data class，`core/host/readingcrypta/ReadingcryptaModel.kt:14`，文件 73 行 —— 地窖规格（不可变，外部只读）。 @property vaultSpanMm 拱跨（毫米），钳到 [1200, 8000]（判据①）。 @pr
- `CryptaState` data class，`core/host/readingcrypta/ReadingcryptaModel.kt:26`，文件 73 行 —— 地窖状态快照（不可变，外部只读）。 @property spec 当前地窖规格；未设拱跨时拱跨恒下限、柱距恒下限（判据⑥ Empty 口径）
- `ReadingcryptaEvent` sealed interface，`core/host/readingcrypta/ReadingcryptaModel.kt:33`，文件 73 行 —— 事件封闭集合：地窖发动作，拱跨  柱距规则收口在 [ReadingcryptaHost]。 *
- `ReadingcryptaMark` enum class，`core/host/readingcrypta/ReadingcryptaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  渗水  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcryptaStage` enum class，`core/host/readingcrypta/ReadingcryptaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  seepage） Empty（未设拱跨） Failed。 *
- `ReadingcryptaStats` data class，`core/host/readingcrypta/ReadingcryptaStats.kt:13`，文件 39 行 —— 阅读地窖统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
