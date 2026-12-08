package io.legado.app.core.host.medgecut

/**
 * 切边工艺宿主（纯 JVM 整数几何，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 页宽或页高为负：进 Failed 态，记非法输入。
 * - 页宽或页高为 0：进 Empty 态，记零页。
 * - 双边废料吃满页宽或页高：进 Degraded 态，记切边吃满。
 * - 以上均未命中：进 Ready 态，给出切后尺寸、切次与废料宽。
 */
class MedgecutHost {

    private val recorder = MedgecutStatsRecorder()

    private var initialized = false
    private var current: MedgecutStage = MedgecutStage.Empty
    private var last: MedgecutOut = blankState(CutStyle.Straight, 0L)

    /** 投递一个切边探测事件，返回切边结果。 */
    fun accept(event: MedgecutEvent): MedgecutOut = when (event) {
        is MedgecutEvent.Probe -> probe(
            pageWidth = event.pageWidth,
            pageHeight = event.pageHeight,
            style = event.style,
            nowMs = event.nowMs,
        )

        MedgecutEvent.Reset -> onReset()
    }

    /** 上报页宽、页高与切边方式，返回切后尺寸、切次与废料宽。 */
    fun probe(
        pageWidth: Int,
        pageHeight: Int,
        style: CutStyle,
        nowMs: Long,
    ): MedgecutOut {
        recorder.recordEvent()
        if (pageWidth < 0 || pageHeight < 0) {
            recorder.recordFailed()
            recorder.recordNegativeInput()
            current = MedgecutStage.Failed
            initialized = true
            last = MedgecutOut(
                style = style,
                cutWidth = 0,
                cutHeight = 0,
                cuts = 0,
                wasteWidth = 0,
                tooThin = false,
                reason = REASON_NEGATIVE,
                nowMs = nowMs,
            )
            return last
        }
        if (pageWidth == 0 || pageHeight == 0) {
            recorder.recordEmpty()
            recorder.recordZeroPage()
            current = MedgecutStage.Empty
            initialized = true
            last = MedgecutOut(
                style = style,
                cutWidth = 0,
                cutHeight = 0,
                cuts = 0,
                wasteWidth = 0,
                tooThin = false,
                reason = REASON_ZERO,
                nowMs = nowMs,
            )
            return last
        }
        val perSide = perSideWaste(style)
        val cuts = cutsFor(style)
        val wasteWidth = 2 * perSide
        val cutWidth = pageWidth - wasteWidth
        val cutHeight = pageHeight - wasteWidth
        if (cutWidth <= 0 || cutHeight <= 0) {
            recorder.recordDegraded()
            recorder.recordOverflow()
            current = MedgecutStage.Degraded
            initialized = true
            last = MedgecutOut(
                style = style,
                cutWidth = cutWidth,
                cutHeight = cutHeight,
                cuts = cuts,
                wasteWidth = wasteWidth,
                tooThin = true,
                reason = REASON_OVERFLOW,
                nowMs = nowMs,
            )
            return last
        }
        recorder.recordReady()
        recordStyle(style)
        current = MedgecutStage.Ready
        initialized = true
        last = MedgecutOut(
            style = style,
            cutWidth = cutWidth,
            cutHeight = cutHeight,
            cuts = cuts,
            wasteWidth = wasteWidth,
            tooThin = false,
            reason = REASON_OK,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前切边只读结果。 */
    fun state(): MedgecutOut = last

    /** 当前宿主显式状态。 */
    fun stage(): MedgecutStage = if (!initialized) MedgecutStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): MedgecutStats = recorder.snapshot()

    private fun perSideWaste(style: CutStyle): Int = when (style) {
        CutStyle.Straight -> WASTE_STRAIGHT
        CutStyle.Deckle -> WASTE_DECKLE
        CutStyle.Bevel -> WASTE_BEVEL
    }

    private fun cutsFor(style: CutStyle): Int = when (style) {
        CutStyle.Straight -> CUTS_STRAIGHT
        CutStyle.Deckle -> CUTS_DECKLE
        CutStyle.Bevel -> CUTS_BEVEL
    }

    private fun recordStyle(style: CutStyle) {
        when (style) {
            CutStyle.Straight -> recorder.recordStraight()
            CutStyle.Deckle -> recorder.recordDeckle()
            CutStyle.Bevel -> recorder.recordBevel()
        }
    }

    private fun onReset(): MedgecutOut {
        initialized = false
        current = MedgecutStage.Empty
        last = blankState(CutStyle.Straight, 0L)
        return last
    }

    private fun blankState(style: CutStyle, nowMs: Long): MedgecutOut = MedgecutOut(
        style = style,
        cutWidth = 0,
        cutHeight = 0,
        cuts = 0,
        wasteWidth = 0,
        tooThin = false,
        reason = REASON_OK,
        nowMs = nowMs,
    )

    private companion object {
        const val WASTE_STRAIGHT = 0
        const val WASTE_DECKLE = 8
        const val WASTE_BEVEL = 12

        const val CUTS_STRAIGHT = 4
        const val CUTS_DECKLE = 4
        const val CUTS_BEVEL = 8

        const val REASON_OK = "ok"
        const val REASON_OVERFLOW = "overflow"
        const val REASON_ZERO = "zeroPage"
        const val REASON_NEGATIVE = "negative"
    }
}
