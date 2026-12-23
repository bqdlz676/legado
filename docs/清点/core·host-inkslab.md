# core / host/inkslab 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkslabHost` class，`core/host/inkslab/InkslabHost.kt:23`，文件 247 行 —— 墨石台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墨浓度与续水 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件
- `SlabSpec` data class，`core/host/inkslab/InkslabModel.kt:14`，文件 73 行 —— 砚台规格（不可变，外部只读）。 @property waterMl 用水量 ml，钳到 [0, 30]（判据①）。 @property gr
- `SlabState` data class，`core/host/inkslab/InkslabModel.kt:26`，文件 73 行 —— 砚台状态快照（不可变，外部只读）。 @property spec 当前砚台规格；无水量信息时水量 0、圈数 0（判据⑥ Empty）。 @p
- `InkslabEvent` sealed interface，`core/host/inkslab/InkslabModel.kt:33`，文件 73 行 —— 事件封闭集合：研墨侧发动作，砚台规则收口在 [InkslabHost]。 *
- `InkslabMark` enum class，`core/host/inkslab/InkslabModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需续水  同参幂等  拒入  非有限输入进 Failed。 *
- `InkslabStage` enum class，`core/host/inkslab/InkslabModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needWater） Empty（未设水量） Failed。 *
- `InkslabStats` data class，`core/host/inkslab/InkslabStats.kt:12`，文件 36 行 —— 墨石台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
