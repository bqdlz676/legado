# core / host/readingporch 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingporchHost` class，`core/host/readingporch/ReadingporchHost.kt:17`，文件 250 行 —— 阅读外廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱距与檐挑深钳制、 遮阳折算与眩雨判定收口在本类，接线侧只能发事件不
- `PorchSpec` data class，`core/host/readingporch/ReadingporchModel.kt:14`，文件 73 行 —— 阅读外廊规格（不可变，外部只读）。 @property columnSpanMm 柱距（mm），钳到 [600, 3000]（判据①）。 @
- `PorchState` data class，`core/host/readingporch/ReadingporchModel.kt:26`，文件 73 行 —— 阅读外廊状态快照（不可变，外部只读）。 @property spec 当前外廊规格；未设柱距时柱距取下限、檐挑深取下限（判据⑥ Empty）
- `ReadingporchEvent` sealed interface，`core/host/readingporch/ReadingporchModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，柱距  檐挑深钳制与眩雨判定收口在 [ReadingporchHost]。 *
- `ReadingporchMark` enum class，`core/host/readingporch/ReadingporchModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  眩雨  同参幂等  拒入  非法输入进 Failed。 *
- `ReadingporchStage` enum class，`core/host/readingporch/ReadingporchModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  rainDrift） Empty（未设柱距） Failed。 *
- `ReadingporchStats` data class，`core/host/readingporch/ReadingporchStats.kt:12`，文件 36 行 —— 阅读外廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
