# core / host/inkwashpan 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkwashpanHost` class，`core/host/inkwashpan/InkwashpanHost.kt:23`，文件 230 行 —— 墨洗盆状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浑浊度与换水 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件
- `WashSpec` data class，`core/host/inkwashpan/InkwashpanModel.kt:14`，文件 73 行 ⚠同名2处 —— 洗笔水盆规格（不可变，外部只读）。 @property waterMl 水量 ml，钳到 [50, 1500]（判据①）。 @propert
- `WashState` data class，`core/host/inkwashpan/InkwashpanModel.kt:26`，文件 73 行 ⚠同名2处 —— 洗笔水盆状态快照（不可变，外部只读）。 @property spec 当前水盆规格；未设水量时水量取下限、笔数 0（判据⑥ Empty）。 
- `InkwashpanEvent` sealed interface，`core/host/inkwashpan/InkwashpanModel.kt:33`，文件 73 行 —— 事件封闭集合：洗笔侧发动作，水盆规则收口在 [InkwashpanHost]。 *
- `InkwashpanMark` enum class，`core/host/inkwashpan/InkwashpanModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需换水  同参幂等  拒入  非有限输入进 Failed。 *
- `InkwashpanStage` enum class，`core/host/inkwashpan/InkwashpanModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  changeWater） Empty（未设水量） Failed。 *
- `InkwashpanStats` data class，`core/host/inkwashpan/InkwashpanStats.kt:12`，文件 36 行 —— 墨洗盆统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
