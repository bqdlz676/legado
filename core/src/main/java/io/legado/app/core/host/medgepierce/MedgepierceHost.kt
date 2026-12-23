package io.legado.app.core.host.medgepierce

/**
 * 装订孔位宿主（纯 JVM 整数几何，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 孔数、页高或总宽为负：进 Failed 态，记非法输入。
 * - 孔数、页高或总宽为 0：进 Empty 态，记零输入。
 * - 两孔以上但顶底距减去边距后间距非正：进 Degraded 态，记纵向吃满。
 * - 以上均未命中：进 Ready 态，给出孔位、间距与加孔建议。
 */
class MedgepierceHost {

    private val recorder = MedgepierceStatsRecorder()

    private var initialized = false
    private var current: MedgepierceStage = MedgepierceStage.Empty
    private var last: MedgepierceOut = blankState(0L)

    /** 投递一个孔位排布事件，返回孔位结果。 */
    fun accept(event: MedgepierceEvent): MedgepierceOut = when (event) {
        is MedgepierceEvent.Probe -> probe(
            holeCount = event.holeCount,
            pageHeight = event.pageHeight,
            totalWidth = event.totalWidth,
            nowMs = event.nowMs,
        )

        MedgepierceEvent.Reset -> onReset()
    }

    /** 上报孔数、页高与总宽，返回每孔纵向位置、孔间距与加孔建议。 */
    fun probe(
        holeCount: Int,
        pageHeight: Int,
        totalWidth: Int,
        nowMs: Long,
    ): MedgepierceOut {
        recorder.recordEvent()
        if (holeCount < 0 || pageHeight < 0 || totalWidth < 0) {
            recorder.recordFailed()
            recorder.recordNegativeInput()
            current = MedgepierceStage.Failed
            initialized = true
            last = blank(negativeReason(), nowMs)
            return last
        }
        if (holeCount == 0 || pageHeight == 0 || totalWidth == 0) {
            recorder.recordEmpty()
            recorder.recordZeroHole()
            current = MedgepierceStage.Empty
            initialized = true
            last = blank(REASON_ZERO, nowMs)
            return last
        }
        val perHoleWidth = totalWidth / holeCount
        val needExtraHole = perHoleWidth > WIDE_PER_HOLE
        if (needExtraHole) {
            recorder.recordExtraHole()
        }
        if (holeCount == 1) {
            recorder.recordReady()
            recorder.recordSingleHole()
            current = MedgepierceStage.Ready
            initialized = true
            last = MedgepierceOut(
                positions = listOf(pageHeight / 2),
                spacing = 0,
                needExtraHole = needExtraHole,
                perHoleWidth = perHoleWidth,
                reason = REASON_OK,
                nowMs = nowMs,
            )
            return last
        }
        val innerHeight = pageHeight - 2 * TOP_MARGIN
        val spacing = innerHeight / (holeCount - 1)
        if (spacing <= 0) {
            recorder.recordDegraded()
            recorder.recordOverflow()
            current = MedgepierceStage.Degraded
            initialized = true
            last = MedgepierceOut(
                positions = emptyList(),
                spacing = spacing,
                needExtraHole = needExtraHole,
                perHoleWidth = perHoleWidth,
                reason = REASON_OVERFLOW,
                nowMs = nowMs,
            )
            return last
        }
        val positions = buildPositions(holeCount, spacing)
        recorder.recordReady()
        current = MedgepierceStage.Ready
        initialized = true
        last = MedgepierceOut(
            positions = positions,
            spacing = spacing,
            needExtraHole = needExtraHole,
            perHoleWidth = perHoleWidth,
            reason = REASON_OK,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前孔位只读结果。 */
    fun state(): MedgepierceOut = last

    /** 当前宿主显式状态。 */
    fun stage(): MedgepierceStage = if (!initialized) MedgepierceStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): MedgepierceStats = recorder.snapshot()

    private fun buildPositions(holeCount: Int, spacing: Int): List<Int> {
        val result = ArrayList<Int>(holeCount)
        var cursor = TOP_MARGIN
        var index = 0
        while (index < holeCount) {
            result.add(cursor)
            cursor += spacing
            index++
        }
        return result
    }

    private fun onReset(): MedgepierceOut {
        initialized = false
        current = MedgepierceStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): MedgepierceOut = blank(REASON_OK, nowMs)

    private fun blank(reason: String, nowMs: Long): MedgepierceOut = MedgepierceOut(
        positions = emptyList(),
        spacing = 0,
        needExtraHole = false,
        perHoleWidth = 0,
        reason = reason,
        nowMs = nowMs,
    )

    private fun negativeReason(): String = REASON_NEGATIVE

    private companion object {
        const val TOP_MARGIN = 20
        const val WIDE_PER_HOLE = 120

        const val REASON_OK = "ok"
        const val REASON_OVERFLOW = "overflow"
        const val REASON_ZERO = "zero"
        const val REASON_NEGATIVE = "negative"
    }
}
