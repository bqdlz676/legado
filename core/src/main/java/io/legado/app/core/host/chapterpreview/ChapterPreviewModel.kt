package io.legado.app.core.host.chapterpreview

/**
 * 章节预览状态机模型（包 C）。
 *
 * 解决什么：章节预览条把有序条目（序号 / 标题 / 摘要）与当前选中项收成一份
 * 不可变快照，迁移规则收口在 [ChapterPreviewHost]。本件不读系统时钟，
 * 纯 JVM 纯数据，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - 条目按 index 升序稳定排序，重复 index 保留先到者计 deduped（判据①）；
 * - [Select] 越界被拒计 rejected（判据②）；
 * - [Next] 在末尾不动、[Prev] 在头部不动，计 noop（判据③）；
 * - title / snippet 空白时用兜底文案填充且不丢条，计 filled（判据④）；
 * - currentIndex 初始为首条条目的 index，空表为 -1（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/**
 * 单条章节预览。
 *
 * @property index 章节序号，同一份清单内唯一。
 * @property title 章节标题；空白由 Host 兜底为 [FALLBACK_TITLE]。
 * @property snippet 章节摘要；空白由 Host 兜底为 [FALLBACK_SNIPPET]。
 */
data class PreviewEntry(
    val index: Int,
    val title: String,
    val snippet: String,
)

/**
 * 预览状态快照（不可变，外部只读）。
 *
 * @property entries 已排序去重后的条目清单。
 * @property currentIndex 当前选中条目的 index；空表为 -1。
 */
data class PreviewState(
    val entries: List<PreviewEntry>,
    val currentIndex: Int,
) {

    companion object {
        /** 空快照：无条目、选中 -1。 */
        val Empty: PreviewState = PreviewState(entries = emptyList(), currentIndex = -1)
    }
}

/** 预览事件封闭集合：迁移规则收口在 [ChapterPreviewHost]。 */
sealed interface ChapterPreviewEvent {

    /** 一批章节数据就绪；Host 负责兜底填充、去重与排序。 */
    data class DataReady(val list: List<PreviewEntry>) : ChapterPreviewEvent

    /** 选中指定 index 的条目；越界被拒。 */
    data class Select(val index: Int) : ChapterPreviewEvent

    /** 移到下一条；末尾不动。 */
    data object Next : ChapterPreviewEvent

    /** 移到上一条；头部不动。 */
    data object Prev : ChapterPreviewEvent

    /** 清空条目与选中项；累计统计不清零。 */
    data object Reset : ChapterPreviewEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class ChapterPreviewMark {
    PLAIN,
    REJECTED,
    NOOP,
    DEDUPED,
    FILLED,
}

/** 宿主显式状态：[Ready] 正常；[Degraded] 有去重 / 兜底填充；[Empty] 无条目；[Failed] 失败预留。 */
enum class ChapterPreviewStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 标题空白兜底文案。 */
const val FALLBACK_TITLE: String = "（无标题）"

/** 摘要空白兜底文案。 */
const val FALLBACK_SNIPPET: String = "（无摘要）"
