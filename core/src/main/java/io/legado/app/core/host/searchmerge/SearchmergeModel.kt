package io.legado.app.core.host.searchmerge

/** 同书多源归并模型：纯 JVM 纯数据，不触数据库与网络。 */

/** 单源书目条目；bookId 与 source 非空白才视为有效。 */
data class MergeEntry(
    val bookId: String,
    val title: String,
    val author: String,
    val description: String?,
    val source: String,
)

/** 归并后的一本书：选定最全条目为正本，副本计数与去重来源数另记。 */
data class MergeBook(
    val bookId: String,
    val canonical: MergeEntry,
    val copyCount: Int,
    val sourceCount: Int,
)

/** 归并报告：书目有序列表 + 副本总数。 */
data class MergeReport(
    val books: List<MergeBook>,
    val copies: Int,
)

/** 宿主四态：Ready 全合法；Degraded 含被剔除非法条；Empty 无源；Failed 全非法。 */
sealed interface MergeStage {

    data object Ready : MergeStage

    data object Degraded : MergeStage

    data object Empty : MergeStage

    data object Failed : MergeStage
}

/** 判定标记：Ok 全合法；Degraded 有条目被剔除；Invalid 全非法；EmptySource 无源。 */
enum class MergeMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合。 */
sealed interface MergeEvent {

    /** 源多源条目就绪，替换内部全量。 */
    data class DataReady(
        val entries: List<MergeEntry>,
    ) : MergeEvent

    /** 按书归并，生成当前报告快照。 */
    data object Compile : MergeEvent

    /** 复位：清空条目与报告；累计统计不清零。 */
    data object Reset : MergeEvent
}
