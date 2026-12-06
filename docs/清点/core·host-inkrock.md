# core / host/inkrock 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkrockHost` class，`core/host/inkrock/InkrockHost.kt:23`，文件 228 行 —— 墨石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，骨力度与糊团 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：
- `RockSpec` data class，`core/host/inkrock/InkrockModel.kt:14`，文件 73 行 —— 墨石规格（不可变，外部只读）。 @property edgeCount 石棱数，钳到 [3, 15]（判据①）。 @property ink
- `RockState` data class，`core/host/inkrock/InkrockModel.kt:26`，文件 73 行 —— 墨石状态快照（不可变，外部只读）。 @property spec 当前墨石规格；未设石棱时石棱取下限、墨积取下限（判据⑥ Empty）。 @
- `InkrockEvent` sealed interface，`core/host/inkrock/InkrockModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，墨石规则收口在 [InkrockHost]。 *
- `InkrockMark` enum class，`core/host/inkrock/InkrockModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  糊团  同参幂等  拒入  非有限输入进 Failed。 *
- `InkrockStage` enum class，`core/host/inkrock/InkrockModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  blob） Empty（未设石棱） Failed。 *
- `InkrockStats` data class，`core/host/inkrock/InkrockStats.kt:12`，文件 36 行 —— 墨石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
