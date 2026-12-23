# core / host/readinglectern 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinglecternHost` class，`core/host/readinglectern/ReadinglecternHost.kt:18`，文件 248 行 —— 阅读诵经架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倾角钳制、 翻页省力度折算与夹伤判定收口在本类，接线侧只能发事件不
- `LecternSpec` data class，`core/host/readinglectern/ReadinglecternModel.kt:14`，文件 73 行 —— 诵经架规格（不可变，外部只读）。 @property slopeDeg 斜面角（度），钳到 [10, 60]（判据①）。 @property
- `LecternState` data class，`core/host/readinglectern/ReadinglecternModel.kt:26`，文件 73 行 —— 诵经架状态快照（不可变，外部只读）。 @property spec 当前诵经架规格；未设斜面时倾角恒 0、夹力 0（判据⑥ Empty 口径
- `ReadinglecternEvent` sealed interface，`core/host/readinglectern/ReadinglecternModel.kt:33`，文件 73 行 —— 事件封闭集合：诵经架发动作，架体规则收口在 [ReadinglecternHost]。 *
- `ReadinglecternMark` enum class，`core/host/readinglectern/ReadinglecternModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  夹伤  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadinglecternStage` enum class，`core/host/readinglectern/ReadinglecternModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  pinching） Empty（未设斜面） Failed。 *
- `ReadinglecternStats` data class，`core/host/readinglectern/ReadinglecternStats.kt:12`，文件 36 行 —— 阅读诵经架统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
