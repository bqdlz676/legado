package io.legado.app.core.host.audiochapter

/** 有声书章节切分模型：纯 JVM 纯数据，本包独立声明记录、快照、事件与四态，不引用其他 host 包。 */

/**
 * 一章的起止切片（endMs 为排他尾界）。
 *
 * @property index 章节全量下标。
 * @property startMs 章首毫秒。
 * @property endMs 章尾排他毫秒。
 * @property lengthMs 本章时长毫秒。
 */
data class ChapterSpan(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val lengthMs: Long,
)

/** 切分快照：全部切片 + 原始总时长与章节数。 */
data class ChapterState(
    val spans: List<ChapterSpan>,
    val totalMs: Long,
    val chapterCount: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [AudiochapterHost]。 */
sealed interface ChapterEvent {
    /** 按总时长与章节数均分，余数前置补到前若干章。 */
    data class Split(
        val totalMs: Long,
        val chapterCount: Int,
    ) : ChapterEvent

    /** 复位：清空切片（累计统计不清零）。 */
    data object Reset : ChapterEvent
}

/** 本包内收口标记：EVEN 整除均分；REMAINDER 有余数已前置修正；INVALID 参数非法。 */
enum class ChapterMark {
    PLAIN,
    EVEN,
    REMAINDER,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 整除均分；[Degraded] 有余数修正；[Empty] 尚未切分；[Failed] 参数非法。
 */
sealed interface ChapterStage {

    data object Ready : ChapterStage

    data object Degraded : ChapterStage

    data object Empty : ChapterStage

    data object Failed : ChapterStage
}
