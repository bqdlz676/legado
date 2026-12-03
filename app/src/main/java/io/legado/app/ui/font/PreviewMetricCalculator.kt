package io.legado.app.ui.font

/**
 * 字体预览行高与基线度量纯函数状态机（WB243）：不读文件系统、不碰 Android、不读全局状态。
 *
 * 为什么存在：字体预览格需要在同一套字号档上把「行框高、基线落位、行间距」算成稳定数值，
 * 供上层绘制样例字与名称标签；平台 `Paint` 的真实度量回填归接线层，本件只出规则化比值与
 * 同口径长度量，同输入两次调用结论逐字段一致。
 *
 * 〔分域〕本件只做预览行框几何度量：不选字体族 / 字重（归 `core/font/TypefacePairing`）、
 * 不裁决缺字回退链（归 [FallbackChainResolver]）、不做注册表缓存编排（归 [FontRegistry]）、
 * 不推网格列数与分页（归 [FontPreviewGridLayout]）。
 *
 * 〔规格锚点〕
 *  - 基准字号 18sp、行距 = 字号 × 1.8：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`。
 *  - 预览字号档 12–32sp：规格切片未给字体预览字号区间，SubtitleStyle 系列亦未实现字号档常量，
 *    本件按下述兜底取值：下限 12sp 与切片-13:7 搜索页云灰 12sp 同档；上限 32sp 为兜底，
 *    预览格样例字超过 32sp 后单格宽度放不下名称标签，可读性先于密度。
 *
 * 〔边界口径〕校验顺序固定：字号闸 → 上伸下延闸 → 行距倍数闸 → 字号上限闸 → 字形行高闸 →
 * 基线落位闸；任一非法落 [PreviewMetricState.Rejected] 并带非空原因，不按 0 / 默认值静默兜底。
 */
object PreviewMetricCalculator {

    // ---- 常量集中区：改口径只改这里，并回读上方 KDoc 依据 ----

    /**
     * 基准字号（sp）：锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「字号：18sp」。
     * 仅作默认口径参考；度量入参由调用方显式传入，本常量不参与校验夹取。
     */
    const val DEFAULT_BODY_SIZE_SP: Float = 18f

    /**
     * 基准行距倍数：锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「行距 = 字号 × 1.8」。
     */
    const val DEFAULT_LINE_SPACING_RATIO: Float = 1.8f

    /**
     * 预览字号档下限（sp，兜底参考值）：与 `docs/落文-规格切片/切片-13-搜索页与字体.md:7`
     * 云灰 12sp 同档；本件不把低于下限列为拒绝分支，仅作预览档参考边界。
     */
    const val MIN_PREVIEW_SIZE_SP: Float = 12f

    /**
     * 预览字号档上限（sp，兜底取值）：规格未给预览字号上限；超过 32sp 后预览格样例字与
     * 名称标签在单格内无法并存，可读性先于密度。超过此值落
     * [MetricRejectReason.FONT_SIZE_ABOVE_UPPER_BOUND]。
     */
    const val MAX_PREVIEW_SIZE_SP: Float = 32f

    /** 行距倍数合法下限：1.0 = 行框与字身等高；低于此值行框压进字身，串行风险高。 */
    const val MIN_LINE_SPACING_RATIO: Float = 1.0f

    /**
     * 竖排列间距倍数基准：锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「列间距 = 字号 × 2.5」。
     */
    const val DEFAULT_COLUMN_GAP_RATIO: Float = 2.5f

    /** 竖排单列字面宽比例：CJK 字面为方形，字面宽 = 字号 × 1。 */
    const val COLUMN_ADVANCE_RATIO: Float = 1.0f

    /** 列间距倍数合法下限：1.0 = 列框与字面宽等高；低于此值列框压进相邻列，串列风险高。 */
    const val MIN_COLUMN_GAP_RATIO: Float = 1.0f

    /**
     * 默认上伸比例（兜底：em 字身上伸占比）。CJK 字面通常占字身约八成八，余为上下留白；
     * 真实字形上伸归平台度量回填，本默认值仅供预览样例落位参考。
     */
    const val DEFAULT_ASCENT_RATIO: Float = 0.88f

    /**
     * 默认下延比例（兜底：em 字身下延占比）。与 [DEFAULT_ASCENT_RATIO] 互补，合起来托住一个字身。
     */
    const val DEFAULT_DESCENT_RATIO: Float = 0.12f

    /**
     * 状态迁移主入口：按事件在既有状态上推进，返回新的不可变状态。
     *
     * @param state 当前状态；首次度量传 [PreviewMetricState.Idle]。
     * @param event 度量事件，见 [PreviewMetricEvent]。
     * @return 迁移后的显式分型状态；非法输入不抛异常、不返回 `null`。
     */
    fun reduce(
        state: PreviewMetricState,
        event: PreviewMetricEvent,
    ): PreviewMetricState = when (event) {
        is PreviewMetricEvent.MeasureRequested -> measure(
            fontSizeSp = event.fontSizeSp,
            ascentRatio = event.ascentRatio,
            descentRatio = event.descentRatio,
            lineSpacingRatio = event.lineSpacingRatio,
        )
        is PreviewMetricEvent.ColumnMeasureRequested -> measureVertical(
            fontSizeSp = event.fontSizeSp,
            ascentRatio = event.ascentRatio,
            descentRatio = event.descentRatio,
            lineSpacingRatio = event.lineSpacingRatio,
            columnGapRatio = event.columnGapRatio,
        )
    }

    /**
     * 度量主入口：给定字号与上伸下延比例，算预览行框高、基线位置与行间距。
     *
     * @param fontSizeSp 预览字号（sp）；≤ 0 落 [MetricRejectReason.NON_POSITIVE_FONT_SIZE]。
     * @param ascentRatio 上伸比例（相对字号）；< 0 落 [MetricRejectReason.NEGATIVE_EXTENT_RATIO]。
     * @param descentRatio 下延比例（相对字号）；< 0 落 [MetricRejectReason.NEGATIVE_EXTENT_RATIO]。
     * @param lineSpacingRatio 行距倍数；< 1 落 [MetricRejectReason.LINE_SPACING_BELOW_ONE]。
     * @return [PreviewMetricState.Measured] 或 [PreviewMetricState.Rejected]；不存在 `null`。
     */
    fun measure(
        fontSizeSp: Float,
        ascentRatio: Float,
        descentRatio: Float,
        lineSpacingRatio: Float,
    ): PreviewMetricState {
        val snapshot = PreviewMetricInput(fontSizeSp, ascentRatio, descentRatio, lineSpacingRatio)

        // 字号闸：≤ 0 时字身占格无定义，显式拒绝，不按 0 静默兜底。
        if (fontSizeSp <= 0f) {
            return reject(
                reason = MetricRejectReason.NON_POSITIVE_FONT_SIZE,
                detail = "字号为 $fontSizeSp（≤ 0），字身占格无定义；须上层回传有效正字号",
                snapshot = snapshot,
            )
        }

        // 上伸 / 下延闸：负比例会把字形顶 / 底翻到基线另一侧，显式拒绝。
        if (ascentRatio < 0f) {
            return reject(
                reason = MetricRejectReason.NEGATIVE_EXTENT_RATIO,
                detail = "上伸比例为 $ascentRatio（< 0），负上伸会把字形顶翻到基线之下；" +
                    "须上层回传非负上伸比例",
                snapshot = snapshot,
            )
        }
        if (descentRatio < 0f) {
            return reject(
                reason = MetricRejectReason.NEGATIVE_EXTENT_RATIO,
                detail = "下延比例为 $descentRatio（< 0），负下延会把字形底翻到基线之上；" +
                    "须上层回传非负下延比例",
                snapshot = snapshot,
            )
        }

        // 行距倍数闸：小于 1 行框压进字身，上下行串行，显式拒绝。
        if (lineSpacingRatio < MIN_LINE_SPACING_RATIO) {
            return reject(
                reason = MetricRejectReason.LINE_SPACING_BELOW_ONE,
                detail = "行距倍数为 $lineSpacingRatio（< $MIN_LINE_SPACING_RATIO），" +
                    "行框压进字身会串行；须上层回传不小于 1 的行距倍数",
                snapshot = snapshot,
            )
        }

        // 字号上限闸：超出预览字号档上限，预览格放不下样例字与标签，显式拒绝。
        if (fontSizeSp > MAX_PREVIEW_SIZE_SP) {
            return reject(
                reason = MetricRejectReason.FONT_SIZE_ABOVE_UPPER_BOUND,
                detail = "字号 $fontSizeSp 超预览上限 $MAX_PREVIEW_SIZE_SP sp；" +
                    "须上层收敛字号档到区间内",
                snapshot = snapshot,
            )
        }

        val ascent = fontSizeSp * ascentRatio
        val descent = fontSizeSp * descentRatio
        val glyphLineHeight = ascent + descent
        val lineBoxHeight = fontSizeSp * lineSpacingRatio

        // 字形行高闸：上伸下延合起来托不住一个字身，字形会被截，显式拒绝。
        if (glyphLineHeight < fontSizeSp) {
            return reject(
                reason = MetricRejectReason.LINE_HEIGHT_BELOW_FONT_SIZE,
                detail = "字形行高 $glyphLineHeight 小于字号 $fontSizeSp：上伸下延比例合计 " +
                    "${ascentRatio + descentRatio} 不足一个字身；须上层核对上伸 / 下延比例",
                snapshot = snapshot,
            )
        }

        val lineGap = lineBoxHeight - glyphLineHeight
        val topLeading = lineGap / 2f
        val bottomLeading = lineGap / 2f
        val baselineOffsetFromTop = topLeading + ascent

        // 基线落位闸：基线（含下延）必须留在行框顶 / 底之内，越界显式拒绝。
        val baselineBelowBox = baselineOffsetFromTop + descent > lineBoxHeight
        val baselineAboveTop = baselineOffsetFromTop < 0f
        if (baselineAboveTop || baselineBelowBox) {
            return reject(
                reason = MetricRejectReason.BASELINE_OUTSIDE_LINE_BOX,
                detail = "基线距行框顶 $baselineOffsetFromTop，含下延后到 " +
                    "${baselineOffsetFromTop + descent}，行框高 $lineBoxHeight；" +
                    "基线落到行框外，须上层核对比例与行距倍数",
                snapshot = snapshot,
            )
        }

        return PreviewMetricState.Measured(
            metrics = PreviewMetric(
                fontSizeSp = fontSizeSp,
                ascentRatio = ascentRatio,
                descentRatio = descentRatio,
                lineSpacingRatio = lineSpacingRatio,
                ascent = ascent,
                descent = descent,
                glyphLineHeight = glyphLineHeight,
                lineBoxHeight = lineBoxHeight,
                baselineOffsetFromTop = baselineOffsetFromTop,
                lineGap = lineGap,
                topLeading = topLeading,
                bottomLeading = bottomLeading,
            ),
        )
    }

    /**
     * 竖排列框度量主入口：沿列向的行框 / 基线口径与 [measure] 一致，块轴另算字面宽与列间距。
     *
     * 规格锚点：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`「列间距 = 字号 × 2.5」。
     *
     * @param fontSizeSp 预览字号（sp）；≤ 0 落 [MetricRejectReason.NON_POSITIVE_FONT_SIZE]。
     * @param ascentRatio 上伸比例；< 0 落 [MetricRejectReason.NEGATIVE_EXTENT_RATIO]。
     * @param descentRatio 下延比例；< 0 落 [MetricRejectReason.NEGATIVE_EXTENT_RATIO]。
     * @param lineSpacingRatio 沿列向行距倍数；< 1 落 [MetricRejectReason.LINE_SPACING_BELOW_ONE]。
     * @param columnGapRatio 列间距倍数；< 1 落 [MetricRejectReason.COLUMN_GAP_RATIO_BELOW_MIN]。
     */
    fun measureVertical(
        fontSizeSp: Float,
        ascentRatio: Float,
        descentRatio: Float,
        lineSpacingRatio: Float,
        columnGapRatio: Float,
    ): PreviewMetricState {
        val snapshot = PreviewMetricInput(
            fontSizeSp = fontSizeSp,
            ascentRatio = ascentRatio,
            descentRatio = descentRatio,
            lineSpacingRatio = lineSpacingRatio,
            columnGapRatio = columnGapRatio,
        )

        // 字号闸：≤ 0 时字身占格无定义，显式拒绝，不按 0 静默兜底。
        if (fontSizeSp <= 0f) {
            return reject(
                reason = MetricRejectReason.NON_POSITIVE_FONT_SIZE,
                detail = "字号为 $fontSizeSp（≤ 0），字身占格无定义；须上层回传有效正字号",
                snapshot = snapshot,
            )
        }

        // 上伸 / 下延闸：负比例会把字形顶 / 底翻到基线另一侧，显式拒绝。
        if (ascentRatio < 0f) {
            return reject(
                reason = MetricRejectReason.NEGATIVE_EXTENT_RATIO,
                detail = "上伸比例为 $ascentRatio（< 0），负上伸会把字形顶翻到基线之下；" +
                    "须上层回传非负上伸比例",
                snapshot = snapshot,
            )
        }
        if (descentRatio < 0f) {
            return reject(
                reason = MetricRejectReason.NEGATIVE_EXTENT_RATIO,
                detail = "下延比例为 $descentRatio（< 0），负下延会把字形底翻到基线之上；" +
                    "须上层回传非负下延比例",
                snapshot = snapshot,
            )
        }

        // 行距倍数闸：小于 1 行框压进字身，上下行串行，显式拒绝。
        if (lineSpacingRatio < MIN_LINE_SPACING_RATIO) {
            return reject(
                reason = MetricRejectReason.LINE_SPACING_BELOW_ONE,
                detail = "行距倍数为 $lineSpacingRatio（< $MIN_LINE_SPACING_RATIO），" +
                    "行框压进字身会串行；须上层回传不小于 1 的行距倍数",
                snapshot = snapshot,
            )
        }

        // 列间距倍数闸：小于 1 列框压进相邻列，串列风险高，显式拒绝。
        if (columnGapRatio < MIN_COLUMN_GAP_RATIO) {
            return reject(
                reason = MetricRejectReason.COLUMN_GAP_RATIO_BELOW_MIN,
                detail = "列间距倍数为 $columnGapRatio（< $MIN_COLUMN_GAP_RATIO），" +
                    "列框压进相邻列；须上层回传不小于 1 的列间距倍数",
                snapshot = snapshot,
            )
        }

        // 字号上限闸：超出预览字号档上限，预览格放不下样例字与标签，显式拒绝。
        if (fontSizeSp > MAX_PREVIEW_SIZE_SP) {
            return reject(
                reason = MetricRejectReason.FONT_SIZE_ABOVE_UPPER_BOUND,
                detail = "字号 $fontSizeSp 超预览上限 $MAX_PREVIEW_SIZE_SP sp；" +
                    "须上层收敛字号档到区间内",
                snapshot = snapshot,
            )
        }

        val ascent = fontSizeSp * ascentRatio
        val descent = fontSizeSp * descentRatio
        val glyphLineHeight = ascent + descent
        val lineBoxHeight = fontSizeSp * lineSpacingRatio

        // 字形行高闸：上伸下延合起来托不住一个字身，字形会被截，显式拒绝。
        if (glyphLineHeight < fontSizeSp) {
            return reject(
                reason = MetricRejectReason.LINE_HEIGHT_BELOW_FONT_SIZE,
                detail = "字形行高 $glyphLineHeight 小于字号 $fontSizeSp：上伸下延比例合计 " +
                    "${ascentRatio + descentRatio} 不足一个字身；须上层核对上伸 / 下延比例",
                snapshot = snapshot,
            )
        }

        val lineGap = lineBoxHeight - glyphLineHeight
        val topLeading = lineGap / 2f
        val bottomLeading = lineGap / 2f
        val baselineOffsetFromTop = topLeading + ascent

        // 基线落位闸：基线（含下延）必须留在行框顶 / 底之内，越界显式拒绝。
        val baselineBelowBox = baselineOffsetFromTop + descent > lineBoxHeight
        val baselineAboveTop = baselineOffsetFromTop < 0f
        if (baselineAboveTop || baselineBelowBox) {
            return reject(
                reason = MetricRejectReason.BASELINE_OUTSIDE_LINE_BOX,
                detail = "基线距行框顶 $baselineOffsetFromTop，含下延后到 " +
                    "${baselineOffsetFromTop + descent}，行框高 $lineBoxHeight；" +
                    "基线落到行框外，须上层核对比例与行距倍数",
                snapshot = snapshot,
            )
        }

        val columnAdvance = fontSizeSp * COLUMN_ADVANCE_RATIO
        val columnGap = fontSizeSp * columnGapRatio
        val column = PreviewColumnMetric(
            fontSizeSp = fontSizeSp,
            columnAdvanceSp = columnAdvance,
            columnGapSp = columnGap,
            columnGapRatio = columnGapRatio,
            columnBoxWidth = columnAdvance + columnGap,
        )

        return PreviewMetricState.Measured(
            metrics = PreviewMetric(
                fontSizeSp = fontSizeSp,
                ascentRatio = ascentRatio,
                descentRatio = descentRatio,
                lineSpacingRatio = lineSpacingRatio,
                ascent = ascent,
                descent = descent,
                glyphLineHeight = glyphLineHeight,
                lineBoxHeight = lineBoxHeight,
                baselineOffsetFromTop = baselineOffsetFromTop,
                lineGap = lineGap,
                topLeading = topLeading,
                bottomLeading = bottomLeading,
                orientation = TextOrientation.VERTICAL,
            ),
            column = column,
        )
    }

    /** 收口拒绝分支：统一构造 [PreviewMetricState.Rejected]，保证原因与快照不丢字段。 */
    private fun reject(
        reason: MetricRejectReason,
        detail: String,
        snapshot: PreviewMetricInput,
    ): PreviewMetricState.Rejected = PreviewMetricState.Rejected(
        reason = reason,
        detail = detail,
        snapshot = snapshot,
    )
}
