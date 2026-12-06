# core / host/tocfloat 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `TocfloatHost` class，`core/host/tocfloat/TocfloatHost.kt:23`，文件 204 行 —— 目录浮层状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，去重  兜底  限额规则收口在本类，接线侧只能发事件不能就地改状态；
- `FloatEntry` data class，`core/host/tocfloat/TocfloatModel.kt:15`，文件 72 行 —— 单条目录条目（不可变，外部只读）。 @property index 条目序号，排序与去重的依据（判据①）。 @property title 
- `FloatState` data class，`core/host/tocfloat/TocfloatModel.kt:28`，文件 72 行 —— 目录浮层状态快照（不可变，外部只读）。 @property entries 去重、兜底、排序与限额之后的条目序列。 @property cu
- `TocfloatEvent` sealed interface，`core/host/tocfloat/TocfloatModel.kt:35`，文件 72 行 —— 事件封闭集合：阅读页侧发动作，去重  兜底  限额规则收口在 [TocfloatHost]。 *
- `FloatMark` enum class，`core/host/tocfloat/TocfloatModel.kt:48`，文件 72 行 —— 本包内收口标记：常规接受  重复去重  空白兜底  超量裁剪  越界拒入。 *
- `FloatStage` enum class，`core/host/tocfloat/TocfloatModel.kt:66`，文件 72 行 —— 宿主四态：Ready  Degraded（有 deduped  filled  trimmed） Empty（无条目） Failed。 *
- `TocfloatStats` data class，`core/host/tocfloat/TocfloatStats.kt:12`，文件 36 行 —— 目录浮层统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
