package io.legado.app.core.render

/**
 * 图文绕排避让规划器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一张浮动插图占位框与一组行盒（行号 + 行宽），按贴左边 / 贴右边给每行算出
 * 正文可用区间（左缩进 / 右缩进 / 可用宽）；图块跨度之外的行恢复整行宽。可用宽小于最小留白
 * 阈值时显式标记挤压，不静默归零宽；图宽超行宽整块拒绝，不做比例压缩（压缩归 sizing 件）。
 * 本件不解码位图、不读字形度量、不做折行分页、不绘像素。
 *
 * 〔分工划界〕行内单行图基线对齐归 [InlineImagePlacer]，气泡内图片尺寸夹取归
 * `core/bubble/BubbleImageFitter.kt`，表格列宽分配归 [TableLayoutPlanner]；本件只算
 * 正文可用行区间，图片自身尺寸换算与绘制由后置接线层另单消费。
 *
 * 〔判定顺序〕零高闸 → 行号负闸 → 跨行上限闸 → 页界闸 → 留白和闸 → 图宽超行宽闸 →
 * 逐行算区间 → 挤压标记。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认占位。
 *
 * 〔幂等口径〕纯函数：同一 [FloatImageBox]、同一行盒列表与本页行数重复规划，状态字段、
 * 行序与事件序列逐项相等；不依赖调用次序、不保留跨图可变状态、不依赖哈希序。
 */
object FloatWrapPlanner {

    /**
     * 规划结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     */
    data class PlanOutcome(
        val state: FloatWrapState,
        val events: List<FloatWrapEvent>,
    )

    /**
     * 单图绕排便捷入口：只取最终状态；需要判定路径事件时走 [planWithEvents]。
     *
     * @param box 图片占位框（坐标、宽高、起始行、跨度、贴边侧、左右留白）。
     * @param lines 行盒列表（行号 + 整行宽）；输出区间按行号升序对齐此表。
     * @param pageLineCount 本页总行数（页界上界，行号 0 起；不含末行号本身）。
     * @return 已排布 / 拒绝两态互斥规划结果。
     */
    fun plan(
        box: FloatImageBox,
        lines: List<FloatLineBox>,
        pageLineCount: Int,
    ): FloatWrapState = planWithEvents(box, lines, pageLineCount).state

    /**
     * 单图绕排全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param box 图片占位框。
     * @param lines 行盒列表。
     * @param pageLineCount 本页总行数。
     */
    fun planWithEvents(
        box: FloatImageBox,
        lines: List<FloatLineBox>,
        pageLineCount: Int,
    ): PlanOutcome {
        val events = mutableListOf<FloatWrapEvent>()
        events += FloatWrapEvent.ImageBoxReceived(box)
        events += FloatWrapEvent.LineBoxesReceived(lines)

        // 零高闸：无占位体量，绕排无从落位；负高同属非法，不补默认高。
        if (box.height <= 0f) {
            return reject(
                events,
                reason = "图片高为 ${box.height}（零或负）：无占位体量，须上层回传正高图片框",
                reasonCode = FloatWrapRejectReason.IMAGE_HEIGHT_ZERO,
                excessWidth = 0f,
            )
        }

        // 行号负闸：起始行号口径倒挂，属规格非法而非可回退项。
        if (box.startLine < 0) {
            return reject(
                events,
                reason = "起始行号为 ${box.startLine}（负，越界）；须上层回传 0 起非负行号",
                reasonCode = FloatWrapRejectReason.LINE_NUMBER_NEGATIVE,
                excessWidth = 0f,
            )
        }

        // 跨行上限闸：跨度行不在 1..MAX_SPAN_LINES 区间即拒绝，不静默收进区间凑体量。
        if (box.spanLines !in 1..FloatWrapThresholds.MAX_SPAN_LINES) {
            return reject(
                events,
                reason = "占位跨行 ${box.spanLines} 行，越界 1.." +
                    "${FloatWrapThresholds.MAX_SPAN_LINES}；须上层回传区间内跨度",
                reasonCode = FloatWrapRejectReason.SPAN_EXCEEDS_MAX,
                excessWidth = 0f,
            )
        }

        val endLine = box.startLine + box.spanLines - 1

        // 页界闸：起始行 / 末行落在本页行数之外即拒绝，图块不溢出本页版心。
        if (pageLineCount <= 0 || box.startLine >= pageLineCount || endLine >= pageLineCount) {
            return reject(
                events,
                reason = "行区间 ${box.startLine}..$endLine 超页界（本页 $pageLineCount 行）；" +
                    "须上层把图块收进本页或另单跨页",
                reasonCode = FloatWrapRejectReason.RANGE_EXCEEDS_PAGE_BOUND,
                excessWidth = 0f,
            )
        }

        val byNo = lines.associateBy { it.lineNo }
        val occupiedWidths = (box.startLine..endLine)
            .mapNotNull { byNo[it]?.lineWidth }

        // 留白和闸：左右留白相加占满任一占位行的整行宽时，图块无落位空间。
        val gapSum = box.gapLeft + box.gapRight
        val gapOverWidth = occupiedWidths.firstOrNull { gapSum > it }
        if (gapOverWidth != null) {
            return reject(
                events,
                reason = "左右留白之和 $gapSum 超行宽 $gapOverWidth；须上层收窄两侧留白",
                reasonCode = FloatWrapRejectReason.SIDE_GAP_SUM_EXCEEDS_LINE_WIDTH,
                excessWidth = 0f,
            )
        }

        // 图宽闸：图宽超过任一占位行整行宽即整块拒绝；超出量如实携带，不在内核压缩放行。
        val widthOver = occupiedWidths.firstOrNull { box.width > it }
        if (widthOver != null) {
            val excess = box.width - widthOver
            return reject(
                events,
                reason = "图片宽 ${box.width} 超行宽 $widthOver（超出 $excess）；" +
                    "等比压缩归 sizing 件，本件不缩放",
                reasonCode = FloatWrapRejectReason.IMAGE_WIDTH_EXCEEDS_LINE_WIDTH,
                excessWidth = excess,
            )
        }

        // 逐行算区间：占位行按贴边侧压一侧缩进；跨度之外的行左右缩进为 0，恢复整行宽。
        val bands = lines
            .sortedBy { it.lineNo }
            .map { line ->
                val occupied = line.lineNo in box.startLine..endLine
                val (leftIndent, rightIndent) = if (!occupied) {
                    0f to 0f
                } else when (box.anchor) {
                    FloatAnchorSide.LEFT -> (box.width + box.gapRight) to 0f
                    FloatAnchorSide.RIGHT -> 0f to (box.width + box.gapLeft)
                }
                FloatTextBand(
                    lineNo = line.lineNo,
                    lineWidth = line.lineWidth,
                    leftIndent = leftIndent,
                    rightIndent = rightIndent,
                )
            }

        // 挤压标记：可用宽小于最小留白阈值的行显式入列；不静默归零宽、不剔除该行。
        val squeezedLines = bands
            .filter { it.usableWidth < FloatWrapThresholds.MIN_SIDE_GAP }
            .map { it.lineNo }

        bands.forEach { band -> events += FloatWrapEvent.BandComputed(band) }
        squeezedLines.forEach { lineNo ->
            events += FloatWrapEvent.SqueezeFlagged(
                lineNo = lineNo,
                usableWidth = bands.first { it.lineNo == lineNo }.usableWidth,
            )
        }

        val state = FloatWrapState.Placed(
            bands = bands,
            squeezed = squeezedLines.isNotEmpty(),
            squeezedLines = squeezedLines,
        )
        events += FloatWrapEvent.DecisionRecorded(state)
        return PlanOutcome(state, events)
    }

    /** 拒绝分支统一出口：落封闭 sealed 状态并记决策事件。 */
    private fun reject(
        events: MutableList<FloatWrapEvent>,
        reason: String,
        reasonCode: FloatWrapRejectReason,
        excessWidth: Float,
    ): PlanOutcome {
        val state = FloatWrapState.Rejected(
            reason = reason,
            reasonCode = reasonCode,
            excessWidth = excessWidth,
        )
        events += FloatWrapEvent.DecisionRecorded(state)
        return PlanOutcome(state, events)
    }
}
