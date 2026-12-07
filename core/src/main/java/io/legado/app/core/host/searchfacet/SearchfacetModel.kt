package io.legado.app.core.host.searchfacet

/** 结果分面统计模型：纯 JVM 纯数据，年份以可空 Int 入参，不引 java.time。 */

/** 单条结果分面项；bookId 非空白才视为有效。 */
data class FacetItem(
    val bookId: String,
    val source: String,
    val category: String,
    val year: Int?,
)

/** 单个分面桶：标签、计数、整数百分比（四舍五入到整）。 */
data class FacetBucket(
    val label: String,
    val count: Int,
    val percent: Int,
)

/** 三档分面汇总：书源、分类、年份；total 为有效条目总数。 */
data class FacetSummary(
    val total: Int,
    val sources: List<FacetBucket>,
    val categories: List<FacetBucket>,
    val years: List<FacetBucket>,
)

/** 宿主四态：Ready 全合法；Degraded 含被剔除非法项；Empty 无源；Failed 全非法。 */
sealed interface FacetStage {

    data object Ready : FacetStage

    data object Degraded : FacetStage

    data object Empty : FacetStage

    data object Failed : FacetStage
}

/** 判定标记：Ok 全合法；Degraded 有项被剔除；Invalid 全非法；EmptySource 无源。 */
enum class FacetMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合。 */
sealed interface FacetEvent {

    /** 源结果条目就绪，替换内部全量。 */
    data class DataReady(
        val items: List<FacetItem>,
    ) : FacetEvent

    /** 统计三档分面，生成当前汇总快照。 */
    data object Compile : FacetEvent

    /** 复位：清空条目与汇总；累计统计不清零。 */
    data object Reset : FacetEvent
}
