package io.legado.app.core.host.booksummary

/**
 * 书籍摘要状态机模型（包 A）。
 *
 * 解决什么：摘要页把元信息（书名 / 作者 / 字数 / 连载状态）、简介正文与封面标记
 * 收成一份不可变快照，迁移规则收口在 [BookSummaryHost]。本件不读系统时钟，
 * 纯 JVM 纯数据，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - 简介超 [ABSTRACT_MAX_LEN] 字截断并补省略号，计 truncated（判据①）；
 * - 简介为空白时显示空串、不渲染占位符，计 blank（判据②）；
 * - 字数 < 0 回落 0，计 invalid（判据③）；
 * - 状态只允许 "连载" / "完结" / "未知"，其他回落 "未知"，计 invalid（判据④）；
 * - 无 meta 时 [SetAbstract] / [SetCover] 被拒，计 rejected（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/**
 * 书籍元信息（规范化后的快照；非法字段已由 Host 回落到合法值）。
 *
 * @property title 书名，原样保留，不做空白兜底。
 * @property author 作者名，原样保留，不做空白兜底。
 * @property wordCount 字数（页）；负数已回落为 0。
 * @property status 连载状态；非法值已回落为 [DEFAULT_STATUS]。
 */
data class SummaryMeta(
    val title: String,
    val author: String,
    val wordCount: Long,
    val status: String,
)

/**
 * 摘要状态快照（不可变，外部只读）。
 *
 * @property meta 当前书籍元信息；null 表示尚未载入任何书籍。
 * @property abstractText 简介正文；空白输入落成空串，不输出占位符。
 * @property hasCover 是否已有封面。
 */
data class SummaryState(
    val meta: SummaryMeta?,
    val abstractText: String,
    val hasCover: Boolean,
) {

    companion object {
        /** 空快照：无元信息、无简介、无封面。 */
        val Empty: SummaryState = SummaryState(meta = null, abstractText = "", hasCover = false)
    }
}

/** 摘要事件封闭集合：迁移规则收口在 [BookSummaryHost]。 */
sealed interface BookSummaryEvent {

    /** 载入书籍元信息；载入后旧简介与封面标记随新书复位。 */
    data class Load(val meta: SummaryMeta) : BookSummaryEvent

    /** 设置简介正文；meta 为 null 时被拒。 */
    data class SetAbstract(val text: String) : BookSummaryEvent

    /** 设置封面标记；meta 为 null 时被拒。 */
    data class SetCover(val hasCover: Boolean) : BookSummaryEvent

    /** 清空元信息、简介与封面标记。 */
    data object Clear : BookSummaryEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : BookSummaryEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class BookSummaryMark {
    PLAIN,
    REJECTED,
    TRUNCATED,
    BLANK,
    INVALID,
}

/** 宿主显式状态：[Ready] 正常；[Degraded] 有截断 / 空白 / 非法回落；[Empty] 无 meta；[Failed] 失败预留。 */
enum class BookSummaryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 简介正文截断上限（字）。 */
const val ABSTRACT_MAX_LEN: Int = 600

/** 合法连载状态白名单。 */
val VALID_STATUS: Set<String> = setOf("连载", "完结", "未知")

/** 非法状态回落值。 */
const val DEFAULT_STATUS: String = "未知"

/** 截断后追加的省略号。 */
const val ABSTRACT_ELLIPSIS: String = "…"
