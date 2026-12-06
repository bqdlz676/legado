# core / host/bookstrap 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookstrapHost` class，`core/host/bookstrap/BookstrapHost.kt:22`，文件 223 行 —— 书脊起脊带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一与带宽缩放 规则收口在本类，接线侧只能发事件不能就地改状态；适
- `BandSpec` data class，`core/host/bookstrap/BookstrapModel.kt:15`，文件 70 行 —— 起脊带（不可变，外部只读）。 @property index 带序序号，同序重复保留先到者（判据⑤）。 @property position
- `StrapState` data class，`core/host/bookstrap/BookstrapModel.kt:27`，文件 70 行 —— 书脊带状态快照（不可变，外部只读）。 @property bands 归一、去重之后的起脊带序列。 @property thicknessM
- `BookstrapEvent` sealed interface，`core/host/bookstrap/BookstrapModel.kt:33`，文件 70 行 —— 事件封闭集合：装订侧发动作，归一与缩放规则收口在 [BookstrapHost]。 *
- `BookstrapMark` enum class，`core/host/bookstrap/BookstrapModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  越界钳制  同序去重  空态拒入  非有限输入进 Failed。 *
- `BookstrapStage` enum class，`core/host/bookstrap/BookstrapModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  deduped） Empty（未设厚度） Failed。 *
- `BookstrapStats` data class，`core/host/bookstrap/BookstrapStats.kt:12`，文件 34 行 —— 书脊带统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
