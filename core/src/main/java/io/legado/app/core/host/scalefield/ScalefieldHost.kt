package io.legado.app.core.host.scalefield

/**
 * 鳞纹版心铺排迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（整数几何）：
 * - 先判负值落 Failed，再判鳞径或版心为零落 Empty；
 * - 每行鳞数 = 版心宽 / 鳞径，行数 = 版心高 / 鳞径，除法前先判鳞径非零；
 * - 行内余宽 > 鳞径 / 2 判需错位；单行或单列放不下整鳞记 oversize 落 Degraded；
 * - 四态 Ready / Degraded / Empty / Failed，Failed 一旦落定不被常规事件覆盖。
 */
class ScalefieldHost {

    /** 当前铺排结果（不可变，外部只读）。 */
    var state: FieldResult = FieldResult(
        bodyWidth = 0,
        bodyHeight = 0,
        scaleDiameter = 0,
        perRow = 0,
        rows = 0,
        remainderWidth = 0,
        remainderHeight = 0,
        totalScales = 0,
        staggerNeeded = false,
        oversize = false,
        rowBreakdown = emptyList(),
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FieldStage = FieldStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FieldMark = FieldMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScalefieldStats = ScalefieldStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FieldEvent): FieldResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FieldEvent.Layout -> onLayout(event)
            FieldEvent.Reset -> onReset()
        }
    }

    private fun onLayout(e: FieldEvent.Layout): FieldResult {
        if (e.bodyWidth < 0 || e.bodyHeight < 0 || e.scaleDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FieldMark.INVALID
            lastHint = "invalid-field-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FieldStage.Failed
            return state
        }
        if (e.scaleDiameter == 0) {
            return markEmpty(
                mark = FieldMark.DIAM_ZERO,
                hint = "field-diam-zero",
                width = e.bodyWidth,
                height = e.bodyHeight,
                diam = e.scaleDiameter,
            )
        }
        if (e.bodyWidth == 0 || e.bodyHeight == 0) {
            return markEmpty(
                mark = FieldMark.BODY_ZERO,
                hint = "field-body-zero",
                width = e.bodyWidth,
                height = e.bodyHeight,
                diam = e.scaleDiameter,
            )
        }
        val perRow = e.bodyWidth / e.scaleDiameter
        val rows = e.bodyHeight / e.scaleDiameter
        val remainderWidth = e.bodyWidth % e.scaleDiameter
        val remainderHeight = e.bodyHeight % e.scaleDiameter
        val half = e.scaleDiameter / 2
        val staggerNeeded = remainderWidth > half
        val oversize = perRow == 0 || rows == 0
        val totalScales = perRow * rows
        val breakdown = buildBreakdown(rows, perRow, remainderWidth, staggerNeeded)
        state = FieldResult(
            bodyWidth = e.bodyWidth,
            bodyHeight = e.bodyHeight,
            scaleDiameter = e.scaleDiameter,
            perRow = perRow,
            rows = rows,
            remainderWidth = remainderWidth,
            remainderHeight = remainderHeight,
            totalScales = totalScales,
            staggerNeeded = staggerNeeded,
            oversize = oversize,
            rowBreakdown = breakdown,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            degradedCount = stats.degradedCount + if (oversize) 1 else 0,
            staggerCount = stats.staggerCount + if (staggerNeeded) 1 else 0,
            rowTotal = stats.rowTotal + rows,
            scaleTotal = stats.scaleTotal + totalScales,
        )
        lastMark = when {
            oversize -> FieldMark.OVERSIZE
            staggerNeeded -> FieldMark.STAGGER
            else -> FieldMark.READY
        }
        lastHint = when {
            oversize -> "field-oversize-scale"
            staggerNeeded -> "field-stagger-gap"
            else -> ""
        }
        refreshStage(oversize)
        return state
    }

    private fun markEmpty(
        mark: FieldMark,
        hint: String,
        width: Int,
        height: Int,
        diam: Int,
    ): FieldResult {
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        lastMark = mark
        lastHint = hint
        reasonCode = 0
        state = FieldResult(
            bodyWidth = width,
            bodyHeight = height,
            scaleDiameter = diam,
            perRow = 0,
            rows = 0,
            remainderWidth = 0,
            remainderHeight = 0,
            totalScales = 0,
            staggerNeeded = false,
            oversize = false,
            rowBreakdown = emptyList(),
        )
        configured = true
        stage = FieldStage.Empty
        return state
    }

    private fun buildBreakdown(
        rows: Int,
        perRow: Int,
        remainderWidth: Int,
        stagger: Boolean,
    ): List<FieldRow> {
        if (rows <= 0) return emptyList()
        val list = ArrayList<FieldRow>(rows)
        for (i in 0 until rows) {
            list.add(
                FieldRow(
                    rowIndex = i,
                    scalesInRow = perRow,
                    rowRemainder = remainderWidth,
                    staggered = stagger && i % 2 == 1,
                ),
            )
        }
        return list
    }

    private fun onReset(): FieldResult {
        state = FieldResult(
            bodyWidth = 0,
            bodyHeight = 0,
            scaleDiameter = 0,
            perRow = 0,
            rows = 0,
            remainderWidth = 0,
            remainderHeight = 0,
            totalScales = 0,
            staggerNeeded = false,
            oversize = false,
            rowBreakdown = emptyList(),
        )
        configured = false
        stage = FieldStage.Empty
        reasonCode = 0
        lastMark = FieldMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(oversize: Boolean) {
        if (stage == FieldStage.Failed) return
        stage = when {
            !configured -> FieldStage.Empty
            oversize -> FieldStage.Degraded
            else -> FieldStage.Ready
        }
    }

    companion object {
        /** 非法入参原因码。 */
        const val CODE_INVALID_INPUT = 1
    }
}
