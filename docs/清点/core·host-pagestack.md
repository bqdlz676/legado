# core / host/pagestack 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `PagestackHost` class，`core/host/pagestack/PagestackHost.kt:22`，文件 241 行 —— 页堆状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，栈位归并与兜底挤出 规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `StackPage` data class，`core/host/pagestack/PagestackModel.kt:14`，文件 74 行 —— 栈内一页（不可变，外部只读）。 @property slot 栈位序号；同 slot 后开覆盖先开（判据①）。 @property titl
- `PagestackState` data class，`core/host/pagestack/PagestackModel.kt:25`，文件 74 行 —— 页堆状态快照（不可变，外部只读）。 @property pages 当前栈内页序列，按打开顺序排列，上限 6 页（判据③）。 @proper
- `PagestackEvent` sealed interface，`core/host/pagestack/PagestackModel.kt:31`，文件 74 行 —— 事件封闭集合：页堆侧发动作，栈位归并  兜底  挤出  纵深钳制规则收口在 [PagestackHost]。 *
- `PagestackMark` enum class，`core/host/pagestack/PagestackModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  同位覆盖  空白兜底  挤出  纵深钳制  空态拒入。 *
- `PagestackStage` enum class，`core/host/pagestack/PagestackModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 overwrite  filled  evicted） Empty（无页） Failed。 *
- `PagestackStats` data class，`core/host/pagestack/PagestackStats.kt:13`，文件 39 行 —— 页堆统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
