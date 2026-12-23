# core / host/readingcollegium2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 5 个。

- `ReadingcollegiumHost` class，`core/host/readingcollegium2/ReadingcollegiumHost.kt:15`，文件 161 行 ⚠同名2处 —— 共读院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，入座  离座封顶落地、 肃静度钳制与满员判定收口在本类，接线侧只能发事
- `CollegiumSpec` data class，`core/host/readingcollegium2/ReadingcollegiumModel.kt:14`，文件 76 行 ⚠同名2处 —— 共读院规格（不可变，外部只读）。 @property seatCount 座席数，钳到 [1, 60]（判据①）。 @property qu
- `CollegiumState` data class，`core/host/readingcollegium2/ReadingcollegiumModel.kt:26`，文件 76 行 ⚠同名2处 —— 共读院状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `ReadingcollegiumEvent` sealed interface，`core/host/readingcollegium2/ReadingcollegiumModel.kt:33`，文件 76 行 ⚠同名2处 —— 事件封闭集合：共读院发动作，入座  离座  肃静规则收口在 [ReadingcollegiumHost]。 *
- `CollegiumMark` enum class，`core/host/readingcollegium2/ReadingcollegiumModel.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  满员达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `CollegiumStage` enum class，`core/host/readingcollegium2/ReadingcollegiumModel.kt:70`，文件 76 行 —— 宿主四态：Empty（空馆） Gathering（有人未满） Full（满员） Closed（已闭馆复位）。 *
- `ReadingcollegiumStats` data class，`core/host/readingcollegium2/ReadingcollegiumStats.kt:13`，文件 69 行 ⚠同名2处 —— 共读院统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
