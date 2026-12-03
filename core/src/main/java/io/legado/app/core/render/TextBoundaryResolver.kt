package io.legado.app.core.render

/**
 * 文本入页边界预检器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕守空文本 / 超长行溢出信号 / 极端字号三类入页出口：字号闸 → 空文本闸 → 列宽与
 * 令牌宽度闸 → 单令牌溢出判定 → 移交断行。本件不排行、不选断点、不反推行高；块级跨页
 * 归 [PageResidualMeasurer] 与 [TablePageSplitter]。
 *
 * 〔判定顺序〕字号有限 / 非正闸 → 区间夹取 → 空文本闸（零长 / 纯空白）→ 列宽闸 → 令牌宽
 * 度闸 → 令牌集一致性闸 → 单令牌超列宽溢出信号。任一非法维度落
 * [BoundaryState.Rejected]，不抛裸异常、不补默认宽度、不静默裁令牌。
 *
 * 〔与既有件边界〕断行与避头尾归 `core/compute/LineBreakPolicy`（横排）与
 * `core/compute/VerticalPunctuationPolicy`（竖排）；空段归类归
 * `core/compute/LayoutPipelineDirector`；行高换算夹取归 [LineHeightResolver]。本件只做
 * 入页前的分类与信号出口，不重复上述任一算法。
 *
 * 〔幂等口径〕纯函数：同一文本 / 令牌 / 列宽 / 字号重复预检，状态、字段与事件序列逐项相等；
 * 不保留跨次可变状态、不依赖哈希序（令牌序固定为输入序）。
 */
object TextBoundaryResolver {

    /**
     * 预检结果：最终状态 + 字号结论 + 按序事件序列。
     */
    data class BoundaryOutcome(
        val state: BoundaryState,
        val font: FontGuard,
        val events: List<BoundaryEvent>,
    )

    /**
     * 预检便捷入口：只取最终状态。
     *
     * @param text 原始正文；空串 / 纯空白落空态出口。
     * @param tokens 行内令牌序列；顺序即落位序。
     * @param columnWidthCells 列宽（格）；须 ≥ [TextBoundaryThresholds.COLUMN_WIDTH_MIN_CELLS]。
     * @param fontSizeSp 字号（sp 口径）；非有限 / 非正拒绝，越区间夹取。
     */
    fun resolve(
        text: String,
        tokens: List<BoundaryToken>,
        columnWidthCells: Float,
        fontSizeSp: Float,
    ): BoundaryState = resolveWithEvents(text, tokens, columnWidthCells, fontSizeSp).state

    /**
     * 预检全量入口：返回状态、字号结论与事件序列；纯函数，重复调用结果逐项相等。
     */
    fun resolveWithEvents(
        text: String,
        tokens: List<BoundaryToken>,
        columnWidthCells: Float,
        fontSizeSp: Float,
    ): BoundaryOutcome {
        val events = mutableListOf<BoundaryEvent>()
        events += BoundaryEvent.RequestReceived(text, tokens, columnWidthCells, fontSizeSp)

        // 字号闸：先于文本闸，字号非法不进入成行推演。
        val font = guardFont(fontSizeSp)
        events += BoundaryEvent.FontGuarded(font)
        if (font is FontGuard.RejectedFont) {
            val state = BoundaryState.Rejected(font.reason, font.reasonCode)
            events += BoundaryEvent.DecisionRecorded(state, font)
            return BoundaryOutcome(state, font, events)
        }

        // 空文本闸：零长度与纯空白分别出口，不造默认段落。
        val emptyReason = when {
            text.isEmpty() -> EmptyReason.ZERO_LENGTH
            text.isBlank() -> EmptyReason.BLANK
            else -> null
        }
        events += BoundaryEvent.EmptinessChecked(emptyReason != null, emptyReason)
        if (emptyReason != null) {
            val state = BoundaryState.Empty(emptyReason, text.length)
            events += BoundaryEvent.DecisionRecorded(state, font)
            return BoundaryOutcome(state, font, events)
        }

        // 列宽闸：非有限 / 低于下限属几何非法。
        if (!columnWidthCells.isFinite() ||
            columnWidthCells < TextBoundaryThresholds.COLUMN_WIDTH_MIN_CELLS
        ) {
            return reject(
                events,
                font,
                "列宽=$columnWidthCells 格（须为 ≥ " +
                    "${TextBoundaryThresholds.COLUMN_WIDTH_MIN_CELLS} 的有限值）",
                BoundaryRejectReason.COLUMN_WIDTH_INVALID,
            )
        }

        // 令牌宽度闸 + 一致性闸：正文非空却无令牌，切段与文本不一致。
        if (tokens.isEmpty()) {
            return reject(
                events,
                font,
                "正文非空但令牌集为空：切段与文本不一致，须上层回传完整令牌序列",
                BoundaryRejectReason.TOKEN_LIST_EMPTY,
            )
        }
        for (token in tokens) {
            if (!token.widthCells.isFinite() || token.widthCells < 0f) {
                return reject(
                    events,
                    font,
                    "令牌「${token.text}」宽=${token.widthCells} 格（须为非负有限值）",
                    BoundaryRejectReason.TOKEN_WIDTH_INVALID,
                )
            }
        }
        events += BoundaryEvent.ValidityChecked(true, null)

        // 单令牌溢出信号：不可断 / 拉丁词超列宽提示裁切标记；CJK 超列宽提示按字硬断。
        // 只出信号与策略方向，断点 / 裁切执行归断行内核。
        val epsilon = TextBoundaryThresholds.WIDTH_EPSILON
        tokens.forEachIndexed { index, token ->
            if (token.widthCells > columnWidthCells + epsilon) {
                val policy = when (token.breakKind) {
                    BreakKind.CJK_CHAR -> OverflowPolicy.HARD_BREAK_CHAR
                    BreakKind.LATIN_WORD, BreakKind.UNBREAKABLE -> OverflowPolicy.CLIP_MARK
                }
                val state = BoundaryState.OverflowUnbreakable(
                    token = token,
                    tokenIndex = index,
                    columnWidthCells = columnWidthCells,
                    policy = policy,
                )
                events += BoundaryEvent.OverflowFlagged(token, policy)
                events += BoundaryEvent.DecisionRecorded(state, font)
                return BoundaryOutcome(state, font, events)
            }
        }

        val state = BoundaryState.ClearToBreak(
            tokens = tokens,
            columnWidthCells = columnWidthCells,
        )
        events += BoundaryEvent.DecisionRecorded(state, font)
        return BoundaryOutcome(state, font, events)
    }

    private fun guardFont(sizeSp: Float): FontGuard {
        if (!sizeSp.isFinite()) {
            return FontGuard.RejectedFont(
                "字号=$sizeSp 非有限值（NaN / ±Infinity）：字号口径非法",
                BoundaryRejectReason.FONT_NON_FINITE,
            )
        }
        if (sizeSp <= 0f) {
            return FontGuard.RejectedFont(
                "字号=$sizeSp（≤ 0）：字号口径非法，须上层回传正字号",
                BoundaryRejectReason.FONT_NOT_POSITIVE,
            )
        }
        return when {
            sizeSp < TextBoundaryThresholds.FONT_SIZE_MIN -> FontGuard.Clamped(
                originalSp = sizeSp,
                effectiveSp = TextBoundaryThresholds.FONT_SIZE_MIN,
                axis = FontAxis.TOO_SMALL,
            )

            sizeSp > TextBoundaryThresholds.FONT_SIZE_MAX -> FontGuard.Clamped(
                originalSp = sizeSp,
                effectiveSp = TextBoundaryThresholds.FONT_SIZE_MAX,
                axis = FontAxis.TOO_LARGE,
            )

            else -> FontGuard.Accepted(sizeSp)
        }
    }

    private fun reject(
        events: MutableList<BoundaryEvent>,
        font: FontGuard,
        reason: String,
        code: BoundaryRejectReason,
    ): BoundaryOutcome {
        events += BoundaryEvent.ValidityChecked(false, reason)
        val state = BoundaryState.Rejected(reason, code)
        events += BoundaryEvent.DecisionRecorded(state, font)
        return BoundaryOutcome(state, font, events)
    }
}
