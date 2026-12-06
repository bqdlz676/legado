# core / host/inkgranite 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkgraniteHost` class，`core/host/inkgranite/InkgraniteHost.kt:23`，文件 228 行 —— 墨岩状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，厚重与壅塞 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
- `GraniteSpec` data class，`core/host/inkgranite/InkgraniteModel.kt:14`，文件 73 行 —— 墨岩规格（不可变，外部只读）。 @property stratumCount 岩层纹数，钳到 [1, 12]（判据①）。 @property
- `GraniteState` data class，`core/host/inkgranite/InkgraniteModel.kt:26`，文件 73 行 —— 墨岩状态快照（不可变，外部只读）。 @property spec 当前墨岩规格；未设岩层时纹数取下限、密度取下限（判据⑥ Empty）。 @
- `InkgraniteEvent` sealed interface，`core/host/inkgranite/InkgraniteModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，墨岩规则收口在 [InkgraniteHost]。 *
- `InkgraniteMark` enum class，`core/host/inkgranite/InkgraniteModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  壅塞  同参幂等  拒入  非有限输入进 Failed。 *
- `InkgraniteStage` enum class，`core/host/inkgranite/InkgraniteModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  clogged） Empty（未设岩层） Failed。 *
- `InkgraniteStats` data class，`core/host/inkgranite/InkgraniteStats.kt:12`，文件 36 行 —— 墨岩统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
