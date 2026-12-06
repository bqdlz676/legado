# core / host/shelfcorner 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfcornerHost` class，`core/host/shelfcorner/ShelfcornerHost.kt:24`，文件 232 行 —— 书架角托状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，角部应力与加固撑 规则收口在本类，接线侧只能发事件不能就地改状态；适
- `CornerSpec` data class，`core/host/shelfcorner/ShelfcornerModel.kt:14`，文件 73 行 ⚠同名2处 —— 角托规格（不可变，外部只读）。 @property shelfWidthDp 格宽 dp，钳到 [200, 1000]（判据①）。 @pro
- `CornerState` data class，`core/host/shelfcorner/ShelfcornerModel.kt:26`，文件 73 行 ⚠同名2处 —— 角托状态快照（不可变，外部只读）。 @property spec 当前角托规格；无格宽信息时格宽取下限、书本数 0（判据⑥ Empty）。 
- `ShelfcornerEvent` sealed interface，`core/host/shelfcorner/ShelfcornerModel.kt:33`，文件 73 行 —— 事件封闭集合：书架侧发动作，角托规则收口在 [ShelfcornerHost]。 *
- `ShelfcornerMark` enum class，`core/host/shelfcorner/ShelfcornerModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需加固撑  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelfcornerStage` enum class，`core/host/shelfcorner/ShelfcornerModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  braced） Empty（未设格宽） Failed。 *
- `ShelfcornerStats` data class，`core/host/shelfcorner/ShelfcornerStats.kt:12`，文件 36 行 —— 书架角托统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
