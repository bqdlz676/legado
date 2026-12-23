package io.legado.app.core.host.audiobookmark

/** 听书书签模型：纯 JVM 纯数据，本包独立声明记录、快照、事件与四态，不引用其他 host 包。 */

/**
 * 听书书签记录。
 *
 * @property id 书签唯一标识。
 * @property chapterId 章节标识（双键之一）。
 * @property positionMs 章内位置毫秒（双键之一）。
 * @property createdAtMs 收录时刻（毫秒入参，不读系统钟）。
 */
data class AudioBookmark(
    val id: String,
    val chapterId: String,
    val positionMs: Long,
    val createdAtMs: Long,
)

/** 书签快照：按 (chapterId, positionMs, createdAtMs) 确定性排序后的只读列表。 */
data class BookmarkState(
    val bookmarks: List<AudioBookmark>,
    val thresholdMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [AudiobookmarkHost]。 */
sealed interface BookmarkEvent {
    /** 书签全量就绪（全量替换），附临近合并阈值毫秒。 */
    data class DataReady(
        val list: List<AudioBookmark>,
        val thresholdMs: Long,
    ) : BookmarkEvent

    /** 收录一条书签；同章同位重复覆盖旧注，临近书签合并留更早者。 */
    data class Add(val bookmark: AudioBookmark) : BookmarkEvent

    /** 删除书签；目标 id 不存在不动作。 */
    data class Remove(val id: String) : BookmarkEvent

    /** 复位：清空书签（累计统计不清零）。 */
    data object Reset : BookmarkEvent
}

/** 本包内收口标记：PLAIN 常规；DUPLICATE 同章同位去重；MERGED 临近合并；INVALID 非法 / 目标缺失；EMPTY_SOURCE 无源。 */
enum class BookmarkMark {
    PLAIN,
    DUPLICATE,
    MERGED,
    INVALID,
    EMPTY_SOURCE,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过去重或合并；[Empty] 零书签；[Failed] 条目非法。
 */
sealed interface BookmarkStage {

    data object Ready : BookmarkStage

    data object Degraded : BookmarkStage

    data object Empty : BookmarkStage

    data object Failed : BookmarkStage
}
