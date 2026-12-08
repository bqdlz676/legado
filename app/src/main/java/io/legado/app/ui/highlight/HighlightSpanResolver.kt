package io.legado.app.ui.highlight

/**
 * 一条已落库的高亮区间：同一章节内的闭开区间 [start, end)。
 *
 * @property chapterKey 章节 / 段落标识；不同段落的区间互不比较、互不吞并。
 * @property start 正文偏移下界（含）。
 * @property end 正文偏移上界（不含）。
 * @property mark 本区间挂的五档标记之一。
 */
data class HighlightSpan(
    val chapterKey: String,
    val start: Int,
    val end: Int,
    val mark: HighlightMark,
)

/**
 * 一次用户选区：闭开区间 [start, end)。
 *
 * @property chapterKeys 选区覆盖到的章节标识；多于一个即跨段落，裁决器拒绝。
 */
data class HighlightSelection(
    val chapterKeys: List<String>,
    val start: Int,
    val end: Int,
)

/** 拒绝原因；每个分支对应一类显式边界，禁止用 null 或静默降级兜底。 */
enum class RejectReason {
    /** 选区没有覆盖任何字符（start == end）。 */
    ZERO_LENGTH,

    /** 选区上下界非法（start > end，或章节标识为空）。 */
    INVALID_RANGE,

    /** 偏移下标越界（负数或超出正文长度）。 */
    OUT_OF_BOUNDS,

    /** 选区长度超过单条高亮上限。 */
    TOO_LONG,

    /** 选区横跨多个段落 / 章节。 */
    CROSS_PARAGRAPH,

    /** 撤销栈为空，没有可撤的标记。 */
    EMPTY_UNDO_STACK,

    /** 选区没有命中任何既有标记区间。 */
    NO_SPAN_HIT,

    /** 既有区间数据本身畸形（start > end）。 */
    MALFORMED_EXISTING,
}

/** 裁决结果密封类；消费方必须穷尽五个分支，不得漏分支后回退默认值。 */
sealed interface HighlightDecision {

    /** 新增：选区与既有区间不相交（含首尾相邻，相邻不自动合并），落一条新标记。 */
    data class Added(val span: HighlightSpan) : HighlightDecision

    /** 覆盖：选区整体吞并既有区间；被吞并区间移除，新区间挂新档。 */
    data class Overwritten(
        /** 被移除的既有区间。 */
        val removed: List<HighlightSpan>,
        /** 覆盖后新落的区间。 */
        val added: HighlightSpan,
        /** 是否发生降级：被移除档位的优先级压过新档位（UI 可据此提示用户）。 */
        val downgraded: Boolean,
    ) : HighlightDecision

    /** 拆分：选区横穿或落入既有区间；旧区间留前后残段，中段改挂新档。 */
    data class Split(
        /** 左残段；选区从旧区间左端之外起笔时为 null。 */
        val before: HighlightSpan?,
        /** 右残段；选区在旧区间右端之前收笔时为 null。 */
        val after: HighlightSpan?,
        /** 中段新落的区间。 */
        val middle: HighlightSpan,
    ) : HighlightDecision

    /** 撤销：选区命中的既有区间整体移除。 */
    data class Removed(val removed: List<HighlightSpan>) : HighlightDecision

    /** 拒绝：带原因与明细，明细用于日志与提示，不回退默认标记。 */
    data class Rejected(val reason: RejectReason, val detail: String) : HighlightDecision
}

/**
 * 高亮五档标记区间裁决器：纯逻辑、零平台依赖，供后续 Compose 阅读页复用。
 *
 * 为什么存在：选区落档前必须先判与既有区间的关系（新增 / 覆盖 / 拆分 /
 * 撤销 / 拒绝），把重叠、相邻、包含、跨段落、超长、空栈撤销等边界收敛到
 * 一处纯函数里，避免各页面各自实现口径漂移。
 */
object HighlightSpanResolver {

    /** 单条高亮正文长度上限（兜底：规格未单列；取一屏半正文量级，防整章误划）。 */
    const val MAX_SELECTION_LENGTH = 500

    /**
     * 对既有标记栈应用一次新选区落档。
     *
     * @param existing 既有区间集合；裁决只在同一 chapterKey 内做比较。
     * @param selection 本次选区。
     * @param mark 要落的档位。
     * @param textLength 本段正文长度，用于越界校验；传负数表示不做长度上界校验。
     */
    fun resolveApply(
        existing: List<HighlightSpan>,
        selection: HighlightSelection,
        mark: HighlightMark,
        textLength: Int,
    ): HighlightDecision {
        validate(existing, selection, textLength)?.let { return it }

        val chapter = selection.chapterKeys.first()
        val matched = existing.matchedBy(chapter, selection.start, selection.end)

        if (matched.isEmpty()) {
            return HighlightDecision.Added(
                HighlightSpan(chapter, selection.start, selection.end, mark)
            )
        }

        val containsAll = matched.all { selection.start <= it.start && it.end <= selection.end }
        return if (containsAll) {
            val added = HighlightSpan(chapter, selection.start, selection.end, mark)
            val downgraded = matched.any { it.mark.dominates(mark) }
            HighlightDecision.Overwritten(matched, added, downgraded)
        } else {
            splitDecision(matched, selection, mark, chapter)
        }
    }

    /**
     * 撤销：移除选区命中的既有区间；栈空、未命中或选区非法一律拒绝并给原因。
     *
     * @param existing 既有区间集合（标记栈）。
     * @param selection 本次撤销选区。
     * @param textLength 本段正文长度；传负数表示不做长度上界校验。
     */
    fun resolveUndo(
        existing: List<HighlightSpan>,
        selection: HighlightSelection,
        textLength: Int = -1,
    ): HighlightDecision {
        if (existing.isEmpty()) {
            return HighlightDecision.Rejected(
                RejectReason.EMPTY_UNDO_STACK,
                "标记栈为空，无可撤销区间"
            )
        }
        validate(existing, selection, textLength)?.let { return it }

        val chapter = selection.chapterKeys.first()
        val matched = existing.matchedBy(chapter, selection.start, selection.end)
        return if (matched.isEmpty()) {
            HighlightDecision.Rejected(
                RejectReason.NO_SPAN_HIT,
                "选区 [$selection.start,$selection.end) 未命中任何既有标记"
            )
        } else {
            HighlightDecision.Removed(matched)
        }
    }

    /** 选区与既有区间的关系判定前置校验；通过返回 null，否则返回拒绝分支。 */
    private fun validate(
        existing: List<HighlightSpan>,
        selection: HighlightSelection,
        textLength: Int,
    ): HighlightDecision.Rejected? {
        existing.firstOrNull { it.start > it.end }?.let {
            return HighlightDecision.Rejected(
                RejectReason.MALFORMED_EXISTING,
                "既有区间 [${it.start},${it.end}) 上下界倒置"
            )
        }
        return when {
            selection.chapterKeys.isEmpty() ->
                HighlightDecision.Rejected(RejectReason.INVALID_RANGE, "章节标识为空")

            selection.chapterKeys.size > 1 ->
                HighlightDecision.Rejected(
                    RejectReason.CROSS_PARAGRAPH,
                    "选区横跨 ${selection.chapterKeys.size} 个段落"
                )

            selection.start < 0 || selection.end < 0 ->
                HighlightDecision.Rejected(
                    RejectReason.OUT_OF_BOUNDS,
                    "偏移下标为负：[${selection.start},${selection.end})"
                )

            selection.end < selection.start ->
                HighlightDecision.Rejected(
                    RejectReason.INVALID_RANGE,
                    "选区上界 ${selection.end} 小于下界 ${selection.start}"
                )

            selection.start == selection.end ->
                HighlightDecision.Rejected(
                    RejectReason.ZERO_LENGTH,
                    "选区长度为 0：[${selection.start},${selection.end})"
                )

            textLength >= 0 && selection.end > textLength ->
                HighlightDecision.Rejected(
                    RejectReason.OUT_OF_BOUNDS,
                    "选区上界 ${selection.end} 超出正文长度 $textLength"
                )

            selection.end - selection.start > MAX_SELECTION_LENGTH ->
                HighlightDecision.Rejected(
                    RejectReason.TOO_LONG,
                    "选区长度 ${selection.end - selection.start} 超过单条上限 $MAX_SELECTION_LENGTH"
                )

            else -> null
        }
    }

    /** 拆分裁决：按命中的既有区间切出前后残段，中段落新档。 */
    private fun splitDecision(
        matched: List<HighlightSpan>,
        selection: HighlightSelection,
        mark: HighlightMark,
        chapter: String,
    ): HighlightDecision.Split {
        val leftmost = matched.minByOrNull { it.start }!!
        val rightmost = matched.maxByOrNull { it.end }!!

        val before = leftmost.takeIf { it.start < selection.start }?.let {
            HighlightSpan(chapter, it.start, selection.start, it.mark)
        }
        val after = rightmost.takeIf { selection.end < it.end }?.let {
            HighlightSpan(chapter, selection.end, it.end, it.mark)
        }
        val middle = HighlightSpan(chapter, selection.start, selection.end, mark)
        return HighlightDecision.Split(before, after, middle)
    }

    /** 取同章节、与选区真实相交（首尾相邻不算相交，不合并）的既有区间。 */
    private fun List<HighlightSpan>.matchedBy(
        chapter: String,
        start: Int,
        end: Int,
    ): List<HighlightSpan> = filter {
        it.chapterKey == chapter && it.start < end && start < it.end
    }
}
