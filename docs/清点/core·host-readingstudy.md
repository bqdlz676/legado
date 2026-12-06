# core / host/readingstudy 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingstudyHost` class，`core/host/readingstudy/ReadingstudyHost.kt:26`，文件 259 行 —— 阅读书斋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，书案  窗光钳制、 静读专注折算与眩光判定收口在本类，接线侧只能发事
- `StudySpec` data class，`core/host/readingstudy/ReadingstudyModel.kt:14`，文件 73 行 —— 书斋规格（不可变，外部只读）。 @property deskCount 书案数，钳到 [1, 6]（判据①）。 @property wind
- `StudyState` data class，`core/host/readingstudy/ReadingstudyModel.kt:26`，文件 73 行 —— 书斋状态快照（不可变，外部只读）。 @property spec 当前书斋规格；未设书案时书案数恒下限 1、窗光比恒下限 0（判据⑥ Emp
- `ReadingstudyEvent` sealed interface，`core/host/readingstudy/ReadingstudyModel.kt:33`，文件 73 行 —— 事件封闭集合：书斋发动作，书案  窗光规则收口在 [ReadingstudyHost]。 *
- `ReadingstudyMark` enum class，`core/host/readingstudy/ReadingstudyModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  眩光  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingstudyStage` enum class，`core/host/readingstudy/ReadingstudyModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  glare） Empty（未设书案） Failed。 *
- `ReadingstudyStats` data class，`core/host/readingstudy/ReadingstudyStats.kt:12`，文件 36 行 —— 阅读书斋统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
