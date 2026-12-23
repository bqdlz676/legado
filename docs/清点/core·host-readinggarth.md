# core / host/readinggarth 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinggarthHost` class，`core/host/readinggarth/ReadinggarthHost.kt:22`，文件 251 行 —— 阅读庭院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，围合比  盖度钳制、 围静度折算与暴露判定收口在本类，接线侧只能发事
- `GarthSpec` data class，`core/host/readinggarth/ReadinggarthModel.kt:14`，文件 73 行 —— 庭院规格（不可变，外部只读）。 @property enclosureRatio 围合比，钳到 [0, 1]，0 为敞开、1 为全围合（判据
- `GarthState` data class，`core/host/readinggarth/ReadinggarthModel.kt:26`，文件 73 行 —— 庭院状态快照（不可变，外部只读）。 @property spec 当前庭院规格；未设围合比时围合比恒 0、盖度 0（判据⑥ Empty 口径
- `ReadinggarthEvent` sealed interface，`core/host/readinggarth/ReadinggarthModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读庭院发动作，围合比  盖度规则收口在 [ReadinggarthHost]。 *
- `ReadinggarthMark` enum class，`core/host/readinggarth/ReadinggarthModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  暴露  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadinggarthStage` enum class，`core/host/readinggarth/ReadinggarthModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  exposed） Empty（未设围合比） Failed。 *
- `ReadinggarthStats` data class，`core/host/readinggarth/ReadinggarthStats.kt:12`，文件 36 行 —— 阅读庭院统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
