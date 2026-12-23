# core / host/readinginfirmary 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinginfirmaryHost` class，`core/host/readinginfirmary/ReadinginfirmaryHost.kt:20`，文件 216 行 —— 阅览室医务所状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制 与劳损  投诉判定收口在本类，接线侧只能发事件不能就地
- `InfirmarySpec` data class，`core/host/readinginfirmary/ReadinginfirmaryModel.kt:23`，文件 88 行 —— 医务所规格（不可变，外部只读）。 @property restRatio 休养比例，归一到 [0, 1]（判据①）。 @property c
- `InfirmaryState` data class，`core/host/readinginfirmary/ReadinginfirmaryModel.kt:35`，文件 88 行 —— 医务所状态快照（不可变，外部只读）。 @property spec 当前医务所规格；未发事件时两维取构造入参钳制后的值（判据⑥ Fresh 
- `InfirmaryEvent` sealed interface，`core/host/readinginfirmary/ReadinginfirmaryModel.kt:42`，文件 88 行 —— 事件封闭集合：医务所侧发动作，比例钳制与劳损  投诉判定收口在 [ReadinginfirmaryHost]。 *
- `InfirmaryMark` enum class，`core/host/readinginfirmary/ReadinginfirmaryModel.kt:58`，文件 88 行 —— 本包内收口标记：常规接受  越界钳制  劳损超限  同参幂等  拒入  非有限输入  已康复。 *
- `InfirmaryStage` enum class，`core/host/readinginfirmary/ReadinginfirmaryModel.kt:82`，文件 88 行 —— 宿主四态：Fresh（初始  未超限） Strained（投诉超限） Treated（诊疗后） Closed（复位后）。 *
- `ReadinginfirmaryStats` data class，`core/host/readinginfirmary/ReadinginfirmaryStats.kt:14`，文件 68 行 —— 阅览室医务所统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离， Host 迁移不读统计；适用条件：后续壳层接线观测打
