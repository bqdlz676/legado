# core / host/shelfcarrel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfcarrelHost` class，`core/host/shelfcarrel/ShelfcarrelHost.kt:23`，文件 239 行 —— 书架阅览格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，可用度与过窄 规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `CarrelSpec` data class，`core/host/shelfcarrel/ShelfcarrelModel.kt:14`，文件 73 行 ⚠同名2处 —— 阅览格规格（不可变，外部只读）。 @property cellWidthDp 格宽 dp，钳到 [600, 1600]（判据①）。 @pro
- `CarrelState` data class，`core/host/shelfcarrel/ShelfcarrelModel.kt:26`，文件 73 行 ⚠同名2处 —— 阅览格状态快照（不可变，外部只读）。 @property spec 当前阅览格规格；未设格宽时格宽取下限、桌深取下限（判据⑥ Empty）。
- `ShelfcarrelEvent` sealed interface，`core/host/shelfcarrel/ShelfcarrelModel.kt:33`，文件 73 行 —— 事件封闭集合：书架侧发动作，阅览格规则收口在 [ShelfcarrelHost]。 *
- `ShelfcarrelMark` enum class，`core/host/shelfcarrel/ShelfcarrelModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  过窄  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelfcarrelStage` enum class，`core/host/shelfcarrel/ShelfcarrelModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tooNarrow） Empty（未设格宽） Failed。 *
- `ShelfcarrelStats` data class，`core/host/shelfcarrel/ShelfcarrelStats.kt:12`，文件 36 行 —— 书架阅览格统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
