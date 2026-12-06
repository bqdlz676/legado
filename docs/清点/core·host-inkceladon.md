# core / host/inkceladon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkceladonHost` class，`core/host/inkceladon/InkceladonHost.kt:18`，文件 253 行 —— 青瓷墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，釉量与窑温 钳制、青釉温润折算与开片过密判定收口在本类，接线侧只能发事
- `CeladonSpec` data class，`core/host/inkceladon/InkceladonModel.kt:14`，文件 73 行 —— 青瓷规格（不可变，外部只读）。 @property glazeG 釉料量（克），钳到 [0, 120]，越界计 clamped（判据①）。 
- `CeladonState` data class，`core/host/inkceladon/InkceladonModel.kt:26`，文件 73 行 —— 青瓷状态快照（不可变，外部只读）。 @property spec 当前釉料量与窑温；未设釉量时釉量取下限、窑温取下限（判据⑥ Empty）。
- `InkceladonEvent` sealed interface，`core/host/inkceladon/InkceladonModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，青瓷规则收口在 [InkceladonHost]。 *
- `InkceladonMark` enum class，`core/host/inkceladon/InkceladonModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  开片过密  同参幂等  拒入  非有限输入进 Failed。 *
- `InkceladonStage` enum class，`core/host/inkceladon/InkceladonModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crazed） Empty（未设釉量） Failed。 *
- `InkceladonStats` data class，`core/host/inkceladon/InkceladonStats.kt:12`，文件 36 行 —— 青瓷墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
