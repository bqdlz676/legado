# core / host/chapterbadge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ChapterbadgeHost` class，`core/host/chapterbadge/ChapterbadgeHost.kt:22`，文件 194 行 —— 章节徽标状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，档位归一与 汇总规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `BadgeStateBadge` data class，`core/host/chapterbadge/ChapterbadgeModel.kt:15`，文件 72 行 —— 单章徽记（不可变，外部只读）。 @property index 章节下标；<0 丢弃（判据④）。 @property status 归一化档
- `ChapterbadgeState` data class，`core/host/chapterbadge/ChapterbadgeModel.kt:27`，文件 72 行 —— 章节徽标状态快照（不可变，外部只读）。 @property badges 归一、剔负下标、裁限之后的徽记序列。 @property summ
- `ChapterbadgeEvent` sealed interface，`core/host/chapterbadge/ChapterbadgeModel.kt:33`，文件 72 行 —— 事件封闭集合：目录侧发动作，归一与汇总规则收口在 [ChapterbadgeHost]。 *
- `ChapterbadgeMark` enum class，`core/host/chapterbadge/ChapterbadgeModel.kt:43`，文件 72 行 —— 本包内收口标记：常规接受  状态非法回落  批注优先  平票  负下标丢弃  超量裁前 300  空态拒入。 *
- `ChapterbadgeStage` enum class，`core/host/chapterbadge/ChapterbadgeModel.kt:66`，文件 72 行 —— 宿主四态：Ready  Degraded（有 invalid  annotated  tie  dropped  trimmed） Empt
- `ChapterbadgeStats` data class，`core/host/chapterbadge/ChapterbadgeStats.kt:13`，文件 41 行 —— 章节徽标统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
