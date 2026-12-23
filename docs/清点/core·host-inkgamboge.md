# core / host/inkgamboge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkgambogeHost` class，`core/host/inkgamboge/InkgambogeHost.kt:18`，文件 262 行 —— 藤黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，脂量钳制、 透亮折算与发暗判定收口在本类，接线侧只能发事件不能就地改状
- `GambogeSpec` data class，`core/host/inkgamboge/InkgambogeModel.kt:14`，文件 73 行 —— 藤黄墨规格（不可变，外部只读）。 @property gambogeResinG 藤黄脂量（克），钳到 [0, 50]（判据①）。 @pro
- `GambogeState` data class，`core/host/inkgamboge/InkgambogeModel.kt:26`，文件 73 行 —— 藤黄墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设脂量时脂量恒 0、水温 0（判据⑥ Empty 口径）。 
- `InkgambogeEvent` sealed interface，`core/host/inkgamboge/InkgambogeModel.kt:33`，文件 73 行 —— 事件封闭集合：藤黄墨发动作，调墨规则收口在 [InkgambogeHost]。 *
- `InkgambogeMark` enum class，`core/host/inkgamboge/InkgambogeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkgambogeStage` enum class，`core/host/inkgamboge/InkgambogeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dulled） Empty（未设脂量） Failed。 *
- `InkgambogeStats` data class，`core/host/inkgamboge/InkgambogeStats.kt:12`，文件 36 行 —— 藤黄墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
