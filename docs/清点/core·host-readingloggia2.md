# core / host/readingloggia2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Readingloggia2Host` class，`core/host/readingloggia2/Readingloggia2Host.kt:23`，文件 257 行 —— 阅读外廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱距  檐口高钳制、 遮阳度折算与曝晒判定收口在本类，接线侧只能发事
- `Loggia2Spec` data class，`core/host/readingloggia2/Readingloggia2Model.kt:14`，文件 73 行 —— 外廊规格（不可变，外部只读）。 @property pillarSpacingDp 廊柱距（dp），钳到 [300, 1500]（判据①）。
- `Loggia2State` data class，`core/host/readingloggia2/Readingloggia2Model.kt:26`，文件 73 行 —— 外廊状态快照（不可变，外部只读）。 @property spec 当前外廊规格；未设柱距时柱距恒上限 1500、檐口高恒下限 400（判据⑥
- `Readingloggia2Event` sealed interface，`core/host/readingloggia2/Readingloggia2Model.kt:33`，文件 73 行 —— 事件封闭集合：阅读外廊发动作，柱距  檐口高规则收口在 [Readingloggia2Host]。 *
- `Readingloggia2Mark` enum class，`core/host/readingloggia2/Readingloggia2Model.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  曝晒  同参幂等  空态拒入  非有限输入进 Failed。 *
- `Readingloggia2Stage` enum class，`core/host/readingloggia2/Readingloggia2Model.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  exposed） Empty（未设柱距） Failed。 *
- `Readingloggia2Stats` data class，`core/host/readingloggia2/Readingloggia2Stats.kt:12`，文件 36 行 —— 阅读外廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
