package io.legado.app.core.host.bmkexport

/** 一条待导出书签：章节下标、章节内偏移、章节标题。 */
data class BmkexportBookmark(
    val chapterIndex: Int,
    val offset: Int,
    val title: String,
)

/** 一行落盘文本及其拆解字段（只读，供对账与回读）。 */
data class BmkexportLine(
    val raw: String,
    val chapterIndex: Int,
    val offset: Int,
    val title: String,
    val length: Int,
)

/** 一次导出结论：行列表、拼接文本、行数、最大行长与被丢弃条数。 */
data class BmkexportResult(
    val lines: List<BmkexportLine>,
    val text: String,
    val lineCount: Int,
    val maxLineLength: Int,
    val droppedCount: Int,
    val invalidCount: Int,
    val checkedAtMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BmkexportHostState {
    /** 最近一次导出全部书签有效。 */
    Ready,

    /** 部分书签有效、部分被丢弃，或最近一次带降级痕迹。 */
    Degraded,

    /** 入参为空列表，没有任何可导出内容。 */
    Empty,

    /** 全部书签字段非法，一行都未能产出。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，导出规则收口在 Host。 */
sealed interface BmkexportEvent {

    /** 发起一次导出：书签列表；时间由 nowMs 携带，不读系统时钟。 */
    data class Export(
        val bookmarks: List<BmkexportBookmark>,
        val nowMs: Long,
    ) : BmkexportEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : BmkexportEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未导出时 latest 取一条全零占位结果，不做 null 兜底。
 */
data class BmkexportState(
    val latest: BmkexportResult,
    val history: List<BmkexportResult>,
)
