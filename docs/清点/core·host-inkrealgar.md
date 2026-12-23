# core / host/inkrealgar 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkrealgarHost` class，`core/host/inkrealgar/InkrealgarHost.kt:17`，文件 243 行 —— 雄黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雄黄量与酒研比 钳制、橙红明度折算与析晶判定收口在本类，接线侧只能发事
- `RealgarSpec` data class，`core/host/inkrealgar/InkrealgarModel.kt:14`，文件 73 行 —— 雄黄墨规格（不可变，外部只读）。 @property realgarG 雄黄量（g），钳到 [0, 60]（判据①）。 @property 
- `RealgarState` data class，`core/host/inkrealgar/InkrealgarModel.kt:26`，文件 73 行 —— 雄黄墨状态快照（不可变，外部只读）。 @property spec 当前雄黄墨规格；未设雄黄量时雄黄 0、酒研比 0（判据⑥ Empty 口
- `InkrealgarEvent` sealed interface，`core/host/inkrealgar/InkrealgarModel.kt:33`，文件 73 行 —— 事件封闭集合：雄黄墨发动作，明度规则收口在 [InkrealgarHost]。 *
- `InkrealgarMark` enum class，`core/host/inkrealgar/InkrealgarModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  析晶  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkrealgarStage` enum class，`core/host/inkrealgar/InkrealgarModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crystallized） Empty（未设雄黄） Failed。 *
- `InkrealgarStats` data class，`core/host/inkrealgar/InkrealgarStats.kt:12`，文件 36 行 —— 雄黄墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
