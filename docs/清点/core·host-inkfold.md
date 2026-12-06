# core / host/inkfold 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkfoldHost` class，`core/host/inkfold/InkfoldHost.kt:22`，文件 205 行 —— 墨褶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，去重与积深规则 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
- `Fold` data class，`core/host/inkfold/InkfoldModel.kt:14`，文件 70 行 —— 一道折痕（不可变，外部只读）。 @property foldIndex 折痕序号；重复序号保留先到者（判据①）。 @property dis
- `InkfoldState` data class，`core/host/inkfold/InkfoldModel.kt:25`，文件 70 行 —— 墨褶状态快照（不可变，外部只读）。 @property folds 去重钳距之后的折痕序列。 @property inkDepth 积深：各
- `InkfoldEvent` sealed interface，`core/host/inkfold/InkfoldModel.kt:31`，文件 70 行 —— 事件封闭集合：书页侧发动作，去重与积深规则收口在 [InkfoldHost]。 *
- `InkfoldMark` enum class，`core/host/inkfold/InkfoldModel.kt:44`，文件 70 行 —— 本包内收口标记：常规接受  序号去重  距离或积深越界钳制  无折痕  非有限拒入  空态拒入。 *
- `InkfoldStage` enum class，`core/host/inkfold/InkfoldModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 deduped  clamped） Empty（无折痕） Failed。 *
- `InkfoldStats` data class，`core/host/inkfold/InkfoldStats.kt:13`，文件 39 行 —— 墨褶统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
