# core / host/annotationsearch 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `AnnotationSearchResult` data class，`core/host/annotationsearch/AnnotationSearchHost.kt:19`，文件 138 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的检索快照 @param mark 判定标
- `AnnotationSearchHost` class，`core/host/annotationsearch/AnnotationSearchHost.kt:36`，文件 138 行 —— 批注检索状态机（纯 JVM，无渲染、无系统时钟）。 迁移口径： - 关键词首尾去空白、连续空白折叠为单空格、大小写归一；归一化后为空则不过滤
- `SearchField` enum class，`core/host/annotationsearch/AnnotationSearchModel.kt:4`，文件 84 行 ⚠同名2处 —— 检索字段：批注正文  批注笔记  所属书名。 *
- `AnnoRow` data class，`core/host/annotationsearch/AnnotationSearchModel.kt:19`，文件 84 行 —— 批注检索单行记录。 @param id 批注唯一标识，稳定不变 @param bookTitle 所属书名，BOOK 字段检索命中此列 @p
- `AnnoSearchState` data class，`core/host/annotationsearch/AnnotationSearchModel.kt:34`，文件 84 行 —— 批注检索只读快照：当前字段、归一化关键词、命中行列表、命中条数。 @param field 当前检索字段 @param keyword 归一
- `AnnotationSearchEvent` sealed interface，`core/host/annotationsearch/AnnotationSearchModel.kt:47`，文件 84 行 —— 批注检索状态机输入事件封闭集合。 视觉层只把检索操作翻译成这些事件；匹配与排序规则全部收口在 [AnnotationSearchHost]，
- `AnnotationSearchMark` enum class，`core/host/annotationsearch/AnnotationSearchModel.kt:68`，文件 84 行 —— 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；NORMALIZED 关键词被归一化。 *
- `AnnotationSearchStage` enum class，`core/host/annotationsearch/AnnotationSearchModel.kt:77`，文件 84 行 —— 宿主显式四态：Ready  Degraded  Empty  Failed。 *
- `AnnotationSearchStats` data class，`core/host/annotationsearch/AnnotationSearchStats.kt:16`，文件 92 行 —— 批注检索状态机只读累计统计：事件总数、被拒数、非法数、钳制数、归一化数、重排数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口
- `AnnotationSearchStatsRecorder` class，`core/host/annotationsearch/AnnotationSearchStats.kt:43`，文件 92 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
