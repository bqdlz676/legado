package io.legado.app.core.host.pageblankx

/** 空态类别：正常 / 章节名空 / 页码未知 / 总页为零。 */
enum class BlankKind {
    NONE,
    CHAPTER_UNTITLED,
    PAGE_UNKNOWN,
    TOTAL_ZERO,
}

/** 空态快照：是否空态、类别、替代文案键、兜底文案与处理建议。 */
data class BlankState(
    val isBlank: Boolean,
    val kind: BlankKind,
    val copyKey: String,
    val fallback: String,
    val suggestion: String,
    val blankCount: Int,
)

/** 空态事件封闭集合：探测、失败、复位收口在 [PageblankxHost]。 */
sealed interface BlankEvent {

    /** 探测章节名/页码/总页是否落入空态；nowMs 口径入参，只用整数。 */
    data class Probe(
        val chapterName: String,
        val currentPage: Int,
        val totalPages: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 探测途中报错；已有快照保留不回滚。 */
    data class Fail(val reason: String) : BlankEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 最近一次处置标记：正常、空态、非法、复合空态等收口枚举。 */
enum class BlankMark {
    PLAIN,
    BLANK,
    INVALID,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
