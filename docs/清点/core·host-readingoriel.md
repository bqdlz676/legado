# core / host/readingoriel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingorielHost` class，`core/host/readingoriel/ReadingorielHost.kt:23`，文件 245 行 —— 阅读凸窗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深钳制、 视野折算与西晒判定收口在本类，接线侧只能发事件不能就地改
- `OrielSpec` data class，`core/host/readingoriel/ReadingorielModel.kt:14`，文件 73 行 —— 凸窗规格（不可变，外部只读）。 @property projectionDp 凸出进深（dp）；钳到 [200, 900]（判据①）。 @p
- `OrielState` data class，`core/host/readingoriel/ReadingorielModel.kt:26`，文件 73 行 —— 凸窗状态快照（不可变，外部只读）。 @property spec 当前凸窗规格；未设凸出时进深取下限、采光比 0（判据⑥ Empty 口径）
- `ReadingorielEvent` sealed interface，`core/host/readingoriel/ReadingorielModel.kt:33`，文件 73 行 —— 事件封闭集合：凸窗侧发动作，视野折算与西晒判定收口在 [ReadingorielHost]。 *
- `ReadingorielMark` enum class，`core/host/readingoriel/ReadingorielModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  西晒  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingorielStage` enum class，`core/host/readingoriel/ReadingorielModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sunBaked） Empty（未设凸出） Failed。 *
- `ReadingorielStats` data class，`core/host/readingoriel/ReadingorielStats.kt:12`，文件 36 行 —— 凸窗统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
