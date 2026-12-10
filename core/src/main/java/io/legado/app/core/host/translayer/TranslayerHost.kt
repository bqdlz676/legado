package io.legado.app.core.host.translayer

/**
 * 整段翻译浮层布局宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 布局口径：
 * - 行映射：原文段与译文段按下标一一配对；译文段少于原文段时，剩余原文段给缺译标记；
 *   译文段多于原文段时，多出的译文段以 sourceIndex = -1 记为溢出段。
 * - 行数折算：段文本按 [wrapChars] 字宽折行，空段占一行；行高取该行两侧行数较大者，
 *   再叠加行间距 [gap]；总高度为各行高度求和。
 * - 段数对齐且无缺译无溢出进 Ready；有缺译或溢出进 Degraded；原文段清单为空进 Empty；
 *   排版参数非法直接进 Failed 态，布局归零位，不做兜底猜测。
 */
class TranslayerHost {

    private val recorder = TranslayerStatsRecorder()

    private var initialized = false
    private var last: LayerReport = emptyReport()

    /** 投递一个布局事件，返回迁移回执。 */
    fun accept(event: LayerEvent): LayerReport = when (event) {
        is LayerEvent.Layout -> layout(
            event.source,
            event.target,
            event.lineHeight,
            event.wrapChars,
            event.gap,
        )
        is LayerEvent.Reset -> onReset()
    }

    /**
     * 按原文段、译文段与排版参数计算行映射与总高度；非法参数返回 INVALID 回执，布局归零。
     */
    fun layout(
        source: List<String>,
        target: List<String>,
        lineHeight: Int,
        wrapChars: Int,
        gap: Int,
    ): LayerReport {
        recorder.recordLayout()
        val invalidReason = validate(lineHeight, wrapChars, gap)
        if (invalidReason.isNotEmpty()) {
            recorder.recordInvalid()
            initialized = true
            last = LayerReport(emptyLayout(), LayerMark.INVALID, invalidReason)
            return last
        }
        if (source.isEmpty()) {
            // 原文段清单为空：保持 Empty 态，不把空布局标记为已初始化。
            last = LayerReport(emptyLayout(), LayerMark.OK, "")
            return last
        }
        val rows = buildRows(source, target, lineHeight, wrapChars, gap)
        val missingCount = rows.count { it.missing }
        val extraCount = rows.count { it.sourceIndex < 0 }
        val totalHeight = rows.sumOf { it.height }
        val layout = LayerLayout(
            rowCount = rows.size,
            totalHeight = totalHeight,
            missingCount = missingCount,
            extraCount = extraCount,
            rows = rows,
        )
        val mark = when {
            missingCount > 0 -> LayerMark.MISSING
            extraCount > 0 -> LayerMark.EXTRA
            else -> LayerMark.OK
        }
        repeat(missingCount) { recorder.recordMissing() }
        repeat(extraCount) { recorder.recordExtra() }
        if (mark == LayerMark.OK) recorder.recordReady() else recorder.recordDegraded()
        initialized = true
        last = LayerReport(layout = layout, mark = mark, reason = "")
        return last
    }

    /** 当前布局只读回执。 */
    fun state(): LayerReport = last

    /** 当前宿主显式状态。 */
    fun stage(): LayerStage = when {
        !initialized -> LayerStage.Empty
        last.mark == LayerMark.INVALID -> LayerStage.Failed
        last.layout.missingCount > 0 || last.layout.extraCount > 0 -> LayerStage.Degraded
        else -> LayerStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TranslayerStats = recorder.snapshot()

    private fun onReset(): LayerReport {
        initialized = false
        last = emptyReport()
        return last
    }

    private fun validate(lineHeight: Int, wrapChars: Int, gap: Int): String {
        if (lineHeight <= 0) return "line height non-positive"
        if (wrapChars <= 0) return "wrap chars non-positive"
        if (gap < 0) return "gap negative"
        return ""
    }

    private fun buildRows(
        source: List<String>,
        target: List<String>,
        lineHeight: Int,
        wrapChars: Int,
        gap: Int,
    ): List<LayerRow> {
        val rowCount = maxOf(source.size, target.size)
        val rows = ArrayList<LayerRow>(rowCount)
        for (i in 0 until rowCount) {
            val hasSource = i < source.size
            val hasTarget = i < target.size
            val sourceLines = if (hasSource) linesOf(source[i], wrapChars) else 0
            val targetLines = if (hasTarget) linesOf(target[i], wrapChars) else 0
            val lineCount = maxOf(sourceLines, targetLines)
            val missing = hasSource && !hasTarget
            rows.add(
                LayerRow(
                    sourceIndex = if (hasSource) i else -1,
                    targetIndex = if (hasTarget) i else -1,
                    sourceLines = sourceLines,
                    targetLines = targetLines,
                    height = lineCount * lineHeight + gap,
                    missing = missing,
                ),
            )
        }
        return rows
    }

    private fun linesOf(text: String, wrapChars: Int): Int {
        val chars = text.length
        if (chars == 0) return 1
        return (chars + wrapChars - 1) / wrapChars
    }

    private fun emptyLayout(): LayerLayout = LayerLayout(
        rowCount = 0,
        totalHeight = 0,
        missingCount = 0,
        extraCount = 0,
        rows = emptyList(),
    )

    private fun emptyReport(): LayerReport = LayerReport(
        layout = emptyLayout(),
        mark = LayerMark.OK,
        reason = "",
    )
}
