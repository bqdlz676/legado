# core / host/annotlist 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `AnnotListHost` class，`core/host/annotlist/AnnotListHost.kt:24`，文件 204 行 —— 批注列表状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §3 判据）： - 类型筛选：kindFilter 空集 = 全部显示；非
- `AnnotKind` enum class，`core/host/annotlist/AnnotListModel.kt:9`，文件 93 行 —— 批注类型：对应古籍五种标记中的四种，第五种由上层扩展。 *
- `Annotation` data class，`core/host/annotlist/AnnotListModel.kt:26`，文件 93 行 ⚠同名2处 —— 一条批注。 @property id 批注唯一标识；完全同 id 只保留首条。 @property bookId 所属书籍标识。 @prop
- `AnnotState` data class，`core/host/annotlist/AnnotListModel.kt:42`，文件 93 行 —— 批注快照（不可变，外部只读）。 @property items 当前类型筛选后可见的批注；原始全量列表保存在 Host 内部。 @prope
- `AnnotEvent` sealed interface，`core/host/annotlist/AnnotListModel.kt:49`，文件 93 行 —— 事件封闭集合：批注侧发动作，迁移规则收口在 [AnnotListHost]。 *
- `AnnotMark` enum class，`core/host/annotlist/AnnotListModel.kt:77`，文件 93 行 —— 本包内收口标记。 [PLAIN] 常规通过；[INVALID] 引用了不存在的 id 或无待删项却确认；[DEGRADED] 有去重。
- `AnnotStage` enum class，`core/host/annotlist/AnnotListModel.kt:87`，文件 93 行 —— 宿主四态：[Ready] 常规；[Degraded] 有去重或非法 id 被拒；[Empty] 零批注； [Failed] 数据缺失，携带可
- `AnnotListStats` data class，`core/host/annotlist/AnnotListStats.kt:11`，文件 35 行 —— 批注列表统计只读快照（累计计数，不参与状态判定）。 口径（对齐 §5 统计契约，按本包取子集）：eventTotal = Host 收到的每
