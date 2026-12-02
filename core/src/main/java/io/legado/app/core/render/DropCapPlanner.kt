package io.legado.app.core.render

/**
 * 首字下沉与首行缩进规划器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一段段首文本与规格（占行数、首行缩进字数），输出 [DropCapState] 四态之一：
 * 下沉成立（首字 + 占行数 + 绕排缩进）、下沉不可行回退缩进（带原因）、纯缩进、拒绝（带原因）。
 * 本件不读字形度量、不读皮肤字号、不做折行分页；绕排格宽按全 / 半角口径折算成格，
 * 真实字形宽度由接线层度量端口回填。
 *
 * 〔判定顺序〕空段闸 → 缩进宽度闸 → 占行数闸 → 非段首闸 → 段首跳空白 → 首字分类 →
 * 接受下沉 / 回退缩进。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认下沉。
 *
 * 〔幂等口径〕纯函数：同一 [DropCapParagraph] 与同一 [DropCapConfig] 重复规划，状态、
 * 字段与事件序列逐项相等；不依赖调用次序、不保留跨段可变状态。
 */
object DropCapPlanner {

    /** 规划规格：占行数与首行缩进字数集中一处注入，阈值边界见 [DropCapThresholds]。 */
    data class DropCapConfig(
        val dropCapLines: Int,
        val firstLineIndentChars: Int,
    ) {
        companion object {
            /** 默认规格：占两行下沉、首行缩进两字；接线层可按页面口径覆盖。 */
            val Default: DropCapConfig = DropCapConfig(
                dropCapLines = DropCapThresholds.DROP_CAP_MIN_LINES,
                firstLineIndentChars = DropCapThresholds.DEFAULT_FIRST_LINE_INDENT_CHARS,
            )
        }
    }

    /**
     * 规划结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     */
    data class PlanOutcome(
        val state: DropCapState,
        val events: List<DropCapEvent>,
    )

    /** 开引号集合：领起对话 / 引文的左向引号。 */
    private val OPEN_QUOTES = setOf('“', '‘', '「', '『', '〈', '《', '〔', '【')

    /** 闭引号集合：右向引号与开引号同属引号族，首字为闭引号同样不下沉。 */
    private val CLOSE_QUOTES = setOf('”', '’', '」', '』', '〉', '》', '〕', '】')

    /** CJK 句读 / 括号 / 间隔号标点集合。 */
    private val CJK_PUNCTUATION = setOf(
        '，', '。', '、', '；', '：', '？', '！', '…', '—', '·', '～', '・',
        '，', '．', '！', '？', '〔', '〕', '〖', '〗',
    )

    /** 半角 ASCII 标点集合。 */
    private val ASCII_PUNCTUATION = setOf(
        '!', '"', '#', '$', '%', '&', '\'', '(', ')', '*', '+', ',', '-', '.',
        '/', ':', ';', '<', '=', '>', '?', '@', '[', '\\', ']', '^', '_',
        '`', '{', '|', '}', '~',
    )

    /**
     * 单段规划便捷入口：只取最终状态；需要判定路径事件时走 [planWithEvents]。
     *
     * @param paragraph 段落输入（文本、是否段首、行高）。
     * @param config 占行数 / 首行缩进字数规格，缺省走 [DropCapConfig.Default]。
     * @return 四态互斥规划结果。
     */
    fun plan(
        paragraph: DropCapParagraph,
        config: DropCapConfig = DropCapConfig.Default,
    ): DropCapState = planWithEvents(paragraph, config).state

    /**
     * 单段规划全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param paragraph 段落输入。
     * @param config 规划规格。
     */
    fun planWithEvents(
        paragraph: DropCapParagraph,
        config: DropCapConfig = DropCapConfig.Default,
    ): PlanOutcome {
        val events = mutableListOf<DropCapEvent>()
        events += DropCapEvent.ParagraphReceived(paragraph)

        // 空段闸：空串与纯空白同属无对象，下沉与缩进都无从落位，不补默认段。
        if (paragraph.text.isBlank()) {
            val state = DropCapState.Rejected(
                reason = "段落为空或纯空白：下沉与缩进均无对象，须上层回传含正文的段落",
                reasonCode = DropCapRejectReason.EMPTY_PARAGRAPH,
                skippedWhitespace = 0,
            )
            events += DropCapEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        // 缩进宽度闸：负缩进口径倒挂，属规格非法而非可回退项；零宽由上层另行裁决。
        if (config.firstLineIndentChars < 0) {
            val state = DropCapState.Rejected(
                reason = "首行缩进字数为 ${config.firstLineIndentChars}（负，越界）；须上层回传非负缩进字数",
                reasonCode = DropCapRejectReason.INDENT_WIDTH_INVALID,
                skippedWhitespace = 0,
            )
            events += DropCapEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        // 占行数闸：硬区间 2..3，出区间拒绝，不静默收进区间凑下沉体量。
        if (config.dropCapLines !in
            DropCapThresholds.DROP_CAP_MIN_LINES..DropCapThresholds.DROP_CAP_MAX_LINES
        ) {
            val state = DropCapState.Rejected(
                reason = "下沉占行数为 ${config.dropCapLines}，越界 " +
                    "${DropCapThresholds.DROP_CAP_MIN_LINES}.." +
                    "${DropCapThresholds.DROP_CAP_MAX_LINES}；须上层回传区间内占行数",
                reasonCode = DropCapRejectReason.LINES_INVALID,
                skippedWhitespace = 0,
            )
            events += DropCapEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        // 非段首闸：下沉只在段落开篇尝试；续接段不处理下沉，只做普通首行缩进。
        if (!paragraph.isParagraphStart) {
            val state = DropCapState.PlainIndent(
                firstLineIndentCells = config.firstLineIndentChars,
                note = "非段首段落：下沉只在段首段尝试，本段只做首行缩进",
            )
            events += DropCapEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        // 段首跳空白：先跳过前导空白再取首字，跳过量如实记录；跳空后无字符按空段拒绝。
        var cursor = 0
        while (cursor < paragraph.text.length && paragraph.text[cursor].isWhitespace()) {
            cursor++
        }
        val skipped = cursor
        if (skipped > 0) {
            events += DropCapEvent.WhitespaceSkipped(skipped)
        }
        if (cursor >= paragraph.text.length) {
            val state = DropCapState.Rejected(
                reason = "段首跳过 $skipped 个空白后无正文：下沉与缩进均无对象",
                reasonCode = DropCapRejectReason.EMPTY_PARAGRAPH,
                skippedWhitespace = skipped,
            )
            events += DropCapEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        val head = paragraph.text[cursor]
        val kind = classify(head)
        events += DropCapEvent.HeadCharInspected(head, kind)

        // 引号 / 标点首字：不做下沉，回退普通首行缩进，原因回源到具体字符与分类。
        when (kind) {
            HeadCharKind.OPEN_QUOTE, HeadCharKind.CLOSE_QUOTE -> {
                val state = DropCapState.FallbackIndent(
                    reason = "首字为引号「$head」：引号领起句不做首字下沉，回退普通首行缩进",
                    reasonCode = FallbackReason.HEAD_IS_QUOTE,
                    skippedWhitespace = skipped,
                    firstLineIndentCells = config.firstLineIndentChars,
                )
                events += DropCapEvent.DecisionRecorded(state)
                return PlanOutcome(state, events)
            }
            HeadCharKind.PUNCTUATION -> {
                val state = DropCapState.FallbackIndent(
                    reason = "首字为标点「$head」：标点无实义体量，不做首字下沉，回退普通首行缩进",
                    reasonCode = FallbackReason.HEAD_IS_PUNCTUATION,
                    skippedWhitespace = skipped,
                    firstLineIndentCells = config.firstLineIndentChars,
                )
                events += DropCapEvent.DecisionRecorded(state)
                return PlanOutcome(state, events)
            }
            HeadCharKind.LETTER -> Unit
            HeadCharKind.WHITESPACE, HeadCharKind.EMPTY -> {
                // 跳空步已消化空白；走到此处属分类兜底，按空段拒绝，不静默下沉。
                val state = DropCapState.Rejected(
                    reason = "首字分类为 ${kind.name}，不具下沉条件；须上层回传含正文的段落",
                    reasonCode = DropCapRejectReason.EMPTY_PARAGRAPH,
                    skippedWhitespace = skipped,
                )
                events += DropCapEvent.DecisionRecorded(state)
                return PlanOutcome(state, events)
            }
        }

        // 下沉成立：绕排左缩进等于首字自身宽度；剩余文本去跳空空白与首字后供绕排段消费。
        val wrapIndent = charWidthCells(head)
        val remainder = paragraph.text.substring(cursor + 1)
        val state = DropCapState.DroppedCap(
            dropChar = head,
            dropLines = config.dropCapLines,
            wrapIndentCells = wrapIndent,
            skippedWhitespace = skipped,
            remainderText = remainder,
        )
        events += DropCapEvent.DecisionRecorded(state)
        return PlanOutcome(state, events)
    }

    /** 首字分类：引号族优先于标点，其余实义字符归 [HeadCharKind.LETTER]。 */
    private fun classify(ch: Char): HeadCharKind = when {
        ch in OPEN_QUOTES -> HeadCharKind.OPEN_QUOTE
        ch in CLOSE_QUOTES -> HeadCharKind.CLOSE_QUOTE
        ch in CJK_PUNCTUATION || ch in ASCII_PUNCTUATION -> HeadCharKind.PUNCTUATION
        else -> HeadCharKind.LETTER
    }

    /** 首字格宽：全角 CJK / 全角符号整格，其余半格；与绕排缩进等宽。 */
    private fun charWidthCells(ch: Char): Float =
        if (isFullWidth(ch)) DropCapThresholds.FULL_WIDTH_CELLS
        else DropCapThresholds.HALF_WIDTH_CELLS

    /** 全角判定：CJK 统一表意 / 扩展 A、CJK 符号区、全角形式区。 */
    private fun isFullWidth(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3000..0x303F ||
            code in 0xFF00..0xFFEF
    }
}
