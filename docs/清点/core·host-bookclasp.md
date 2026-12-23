# core / host/bookclasp 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookclaspHost` class，`core/host/bookclasp/BookclaspHost.kt:22`，文件 209 行 —— 书扣状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，长度  张力钳制与 卡滞判定收口在本类，接线侧只能发事件不能就地改状态；
- `ClaspSpec` data class，`core/host/bookclasp/BookclaspModel.kt:14`，文件 73 行 —— 书扣规格（不可变，外部只读）。 @property tongueMm 扣舌长度 mm，钳到 [4, 40]，越界计 clamped（判据①）
- `ClaspState` data class，`core/host/bookclasp/BookclaspModel.kt:26`，文件 73 行 —— 书扣状态快照（不可变，外部只读）。 @property spec 当前规格。 @property angleDeg 扣合角度 = 30 + 
- `BookclaspEvent` sealed interface，`core/host/bookclasp/BookclaspModel.kt:33`，文件 73 行 —— 事件封闭集合：函套侧发动作，钳制、卡滞与扣合校验规则收口在 [BookclaspHost]。 *
- `BookclaspMark` enum class，`core/host/bookclasp/BookclaspModel.kt:49`，文件 73 行 —— 本包内收口标记：常规接受  双向钳制  太紧卡滞  被拒  非法输入。 *
- `BookclaspStage` enum class，`core/host/bookclasp/BookclaspModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stiff） Empty（未设扣舌） Failed。 *
- `BookclaspStats` data class，`core/host/bookclasp/BookclaspStats.kt:12`，文件 34 行 —— 书扣统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
