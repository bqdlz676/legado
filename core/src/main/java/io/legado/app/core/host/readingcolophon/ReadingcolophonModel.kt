package io.legado.app.core.host.readingcolophon

/**
 * 尾记摘要模型：一段阅读结束后汇总几帖几页、跨几章、平均每页字数。纯 JVM，不引用其他 host 包。
 */

/** 一次章内阅读记录；四个计数均必须 >= 0。 */
data class ColophonEntry(
    val chapterIndex: Int,
    val quireCount: Int,
    val pageCount: Int,
    val charCount: Int,
)

/** 尾记摘要快照（不可变，外部只读）。 */
data class ColophonState(
    val entries: List<ColophonEntry>,
    val totalQuire: Int,
    val totalPage: Int,
    val totalChapter: Int,
    val totalChars: Int,
    val avgCharsPerPage: Int,
    val finishedAtMs: Long,
)

/** 事件封闭集合：阅读侧发动作，收口规则在 [ReadingcolophonHost]。 */
sealed interface ColophonEvent {

    /** 记录一条章内阅读；计数为负记 INVALID，整条丢弃。 */
    data class Record(val entry: ColophonEntry) : ColophonEvent

    /** 结束本段阅读；[nowMs] 为调用方给定时刻戳，本包不读系统钟。 */
    data class Finish(val nowMs: Long) : ColophonEvent

    /** 尾记数据缺失，落 Failed。 */
    data class EntryMissing(val reason: String) : ColophonEvent

    /** 复位：清空全部阅读记录。 */
    data object Reset : ColophonEvent
}

/** 收口标记：[PLAIN] 常规；[INVALID] 计数为负被丢弃；[DEGRADED] 本包无降级支路。 */
enum class ColophonMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 已有记录；[Degraded] 本包无降级支路；[Empty] 零记录；[Failed] 数据缺失。 */
sealed interface ColophonStage {
    data object Ready : ColophonStage
    data object Degraded : ColophonStage
    data object Empty : ColophonStage
    data object Failed : ColophonStage
}
