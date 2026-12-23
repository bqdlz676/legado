# core / host/ridgefold 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `RidgefoldHost` class，`core/host/ridgefold/RidgefoldHost.kt:22`，文件 244 行 —— 山脊折线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一与投影规则 收口在本类，接线侧只能发事件不能就地改状态；适用条件
- `RidgePoint` data class，`core/host/ridgefold/RidgefoldModel.kt:14`，文件 76 行 —— 山脊折点（归一化之后不可变，外部只读）。 @property x 横轴位置，钳到 [0, 1]（判据②）。 @property height
- `RidgeState` data class，`core/host/ridgefold/RidgefoldModel.kt:26`，文件 76 行 —— 山脊状态快照（不可变，外部只读）。 @property points 归一化去重之后的折点序列。 @property viewTilt 视点
- `RidgefoldEvent` sealed interface，`core/host/ridgefold/RidgefoldModel.kt:33`，文件 76 行 —— 事件封闭集合：地形侧发动作，归一与投影规则收口在 [RidgefoldHost]。 *
- `RidgeMark` enum class，`core/host/ridgefold/RidgefoldModel.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  高度非法  越界钳制  点不足成脊  同 x 去重  空态拒入。 *
- `RidgeStage` enum class，`core/host/ridgefold/RidgefoldModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  invalid  deduped） Empty（无点） Failed。 *
- `RidgefoldStats` data class，`core/host/ridgefold/RidgefoldStats.kt:12`，文件 38 行 —— 山脊折线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
