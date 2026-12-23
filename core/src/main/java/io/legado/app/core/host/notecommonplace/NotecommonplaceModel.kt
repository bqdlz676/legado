package io.legado.app.core.host.notecommonplace

/** 摘注去重合并（commonplace）模型：纯 JVM 纯数据，本包独立声明记录、回执与四态。 */

/** 一条摘注记录；同书同章同起止才视为重复。 */
data class CommonplaceEntry(
    val id: String,
    val bookId: String,
    val chapterId: String,
    val startOffset: Int,
    val endOffset: Int,
    val text: String,
    val createdAtMs: Long,
)

/** 合并簇：保留最早收录者为代表，重复条目计数累加。 */
data class MergedNote(
    val representative: CommonplaceEntry,
    val occurrences: Int,
    val duplicateIds: List<String>,
)

/** 宿主显式四态：Ready 无重复；Degraded 发生过合并；Empty 无源；Failed 非法。 */
sealed interface CommonplaceStage {

    data object Ready : CommonplaceStage

    data object Degraded : CommonplaceStage

    data object Empty : CommonplaceStage

    data object Failed : CommonplaceStage
}

/** 判定标记：Ok 首落；Merged 并入；Invalid 非法；EmptySource 无源。 */
enum class CommonplaceMark {

    Ok,
    Merged,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合。 */
sealed interface CommonplaceEvent {

    /** 源摘注就绪，按去重口径重建全表。 */
    data class DataReady(
        val entries: List<CommonplaceEntry>,
    ) : CommonplaceEvent

    /** 收录一条摘注；命中重复则并入既有簇。 */
    data class Ingest(
        val entry: CommonplaceEntry,
    ) : CommonplaceEvent

    /** 复位：清空全表；累计统计不清零。 */
    data object Reset : CommonplaceEvent
}
