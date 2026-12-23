package io.legado.app.core.host.pagefooter

/** 页脚保留段：角色、原文、实际保留字符数、截断位与是否被截断。 */
data class FooterSegment(
    val role: String,
    val original: String,
    val kept: Int,
    val cutAt: Int,
    val truncated: Boolean,
)

/** 页脚装配快照：已装配文本、保留段、被裁掉的段角色与可用字符槽。 */
data class FooterState(
    val assembled: Boolean,
    val segments: List<FooterSegment>,
    val composed: String,
    val droppedRoles: List<String>,
    val availChars: Int,
)

/** 页脚事件封闭集合：装配、失败、复位收口在 [PagefooterHost]。 */
sealed interface FooterEvent {

    /** 按屏宽与字号取舍页码/总页/章内进度/剩余分钟；nowMs 口径入参，只用整数。 */
    data class Assemble(
        val currentPage: Int,
        val totalPages: Int,
        val chapterProgress: Int,
        val remainMinutes: Int,
        val screenWidth: Int,
        val fontSize: Int,
        val nowMs: Long,
    ) : FooterEvent

    /** 装配途中报错；已有段保留不回滚。 */
    data class Fail(val reason: String) : FooterEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : FooterEvent
}

/** 最近一次处置标记：取舍、截断、空态、非法等收口枚举。 */
enum class FooterMark {
    PLAIN,
    DROPPED,
    TRUNCATED,
    EMPTY,
    INVALID,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class FooterStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
