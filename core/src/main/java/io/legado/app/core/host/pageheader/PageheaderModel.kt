package io.legado.app.core.host.pageheader

/** 页眉保留段：角色、原文、实际保留字符数、截断位与是否被截断。 */
data class HeaderSegment(
    val role: String,
    val original: String,
    val kept: Int,
    val cutAt: Int,
    val truncated: Boolean,
)

/** 页眉装配快照：已装配文本、保留段、被裁掉的段角色与可用字符槽。 */
data class HeaderState(
    val assembled: Boolean,
    val segments: List<HeaderSegment>,
    val composed: String,
    val droppedRoles: List<String>,
    val availChars: Int,
)

/** 页眉事件封闭集合：装配、失败、复位收口在 [PageheaderHost]。 */
sealed interface HeaderEvent {

    /** 按屏宽与字号取舍书名/章节名/章节序；nowMs 口径入参，只用整数。 */
    data class Assemble(
        val bookName: String,
        val chapterName: String,
        val chapterOrder: Int,
        val screenWidth: Int,
        val fontSize: Int,
        val nowMs: Long,
    ) : HeaderEvent

    /** 装配途中报错；已有段保留不回滚。 */
    data class Fail(val reason: String) : HeaderEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : HeaderEvent
}

/** 最近一次处置标记：取舍、截断、空态、非法等收口枚举。 */
enum class HeaderMark {
    PLAIN,
    DROPPED,
    TRUNCATED,
    EMPTY,
    INVALID,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class HeaderStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
