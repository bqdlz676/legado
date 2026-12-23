package io.legado.app.core.host.bmkimport

/** 一条解析成功的书签条目：章节下标、偏移、标题与来源行号（1 起）。 */
data class BmkimportEntry(
    val chapterIndex: Int,
    val offset: Int,
    val title: String,
    val sourceLine: Int,
)

/** 跳过原因封闭集合；解析全程不抛异常，坏行以原因码收口。 */
enum class BmkimportReason {
    /** 合规通过。 */
    OK,

    /** 空行或纯空白行，跳过且不计坏行。 */
    EMPTY_LINE,

    /** 竖线分段数不是三段。 */
    SEGMENT_COUNT,

    /** 章节下标不是纯数字。 */
    CHAPTER_NOT_NUMBER,

    /** 章节下标为负。 */
    CHAPTER_NEGATIVE,

    /** 偏移不是纯数字。 */
    OFFSET_NOT_NUMBER,

    /** 偏移为负。 */
    OFFSET_NEGATIVE,

    /** 标题段为空白。 */
    TITLE_BLANK,

    /** 入参文本本身不可解析（预留收口）。 */
    INVALID_INPUT,
}

/** 一条坏行记录：行号、原因码、原因键、原始行文本。 */
data class BmkimportIssue(
    val lineNumber: Int,
    val reason: BmkimportReason,
    val reasonKey: String,
    val raw: String,
)

/** 一次解析结论：条目、坏行记录、好行数、坏行数、空行数。 */
data class BmkimportResult(
    val entries: List<BmkimportEntry>,
    val issues: List<BmkimportIssue>,
    val goodLineCount: Int,
    val badLineCount: Int,
    val emptyLineCount: Int,
    val checkedAtMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BmkimportHostState {
    /** 最近一次解析全部行合规。 */
    Ready,

    /** 部分行合规、部分坏行，或最近一次带降级痕迹。 */
    Degraded,

    /** 输入文本为空，没有可解析内容。 */
    Empty,

    /** 全部非空行都是坏行。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，解析规则收口在 Host。 */
sealed interface BmkimportEvent {

    /** 发起一次解析：行式文本；时间由 nowMs 携带。 */
    data class Parse(
        val text: String,
        val nowMs: Long,
    ) : BmkimportEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : BmkimportEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未解析时 latest 取一条全零占位结果，不做 null 兜底。
 */
data class BmkimportState(
    val latest: BmkimportResult,
    val history: List<BmkimportResult>,
)
