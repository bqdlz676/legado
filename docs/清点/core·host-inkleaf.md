# core / host/inkleaf 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkleafHost` class，`core/host/inkleaf/InkleafHost.kt:24`，文件 169 行 —— 墨叶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，短段跳过  同段去重  超长截断  按序重排规则收口在本类，接线侧只能发
- `Leaf` data class，`core/host/inkleaf/InkleafModel.kt:14`，文件 65 行 —— 一片墨叶（不可变，外部只读）。 @property paraIndex 归属段落序号，用于同段去重与按序稳定排序（判据③⑤）。 @prope
- `InkleafState` data class，`core/host/inkleaf/InkleafModel.kt:25`，文件 65 行 —— 墨叶状态快照（不可变，外部只读）。 @property leaves 当前墨叶序列；按 paraIndex 稳定排序（判据⑤）。 @prop
- `InkleafEvent` sealed interface，`core/host/inkleaf/InkleafModel.kt:31`，文件 65 行 —— 事件封闭集合：墨叶侧发动作，跳过  去重  截断  排序规则收口在 [InkleafHost]。 *
- `InkleafMark` enum class，`core/host/inkleaf/InkleafModel.kt:41`，文件 65 行 —— 本包内收口标记：常规接受  短段跳过  同段去重  超长截断  空态或 Failed 拒入。 *
- `InkleafStage` enum class，`core/host/inkleaf/InkleafModel.kt:59`，文件 65 行 —— 宿主四态：Ready  Degraded（有 skipped  deduped  trimmed） Empty（无段落） Failed。 *
- `InkleafStats` data class，`core/host/inkleaf/InkleafStats.kt:12`，文件 36 行 —— 墨叶统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
