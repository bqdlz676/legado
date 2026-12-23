package io.legado.app.core.host.medgeseal

/**
 * 封边耗材宿主（纯 JVM 整数几何，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 封边宽、页数或总长上限为负：进 Failed 态，记非法输入。
 * - 封边宽、页数或总长上限为 0：进 Empty 态，记零输入。
 * - 耗材总长超出给定上限：进 Degraded 态，记耗材不足并给出缺口。
 * - 以上均未命中：进 Ready 态，给出每页耗材、总长与够用标志。
 */
class MedgesealHost {

    private val recorder = MedgesealStatsRecorder()

    private var initialized = false
    private var current: MedgesealStage = MedgesealStage.Empty
    private var last: MedgesealOut = blankState(0L)

    /** 投递一个耗材核算事件，返回耗材结果。 */
    fun accept(event: MedgesealEvent): MedgesealOut = when (event) {
        is MedgesealEvent.Probe -> probe(
            sealWidth = event.sealWidth,
            pageCount = event.pageCount,
            totalLimit = event.totalLimit,
            nowMs = event.nowMs,
        )

        MedgesealEvent.Reset -> onReset()
    }

    /** 上报封边宽、页数与总长上限，返回每页耗材、总长与是否够用。 */
    fun probe(
        sealWidth: Int,
        pageCount: Int,
        totalLimit: Int,
        nowMs: Long,
    ): MedgesealOut {
        recorder.recordEvent()
        if (sealWidth < 0 || pageCount < 0 || totalLimit < 0) {
            recorder.recordFailed()
            recorder.recordNegativeInput()
            current = MedgesealStage.Failed
            initialized = true
            last = blank(REASON_NEGATIVE, nowMs)
            return last
        }
        if (sealWidth == 0 || pageCount == 0 || totalLimit == 0) {
            recorder.recordEmpty()
            recorder.recordZero()
            current = MedgesealStage.Empty
            initialized = true
            last = blank(REASON_ZERO, nowMs)
            return last
        }
        val perPageLength = sealWidth * SEAL_SIDES
        val totalLength = perPageLength * pageCount
        val deficit = totalLength - totalLimit
        if (deficit > 0) {
            recorder.recordDegraded()
            recorder.recordShort()
            current = MedgesealStage.Degraded
            initialized = true
            last = MedgesealOut(
                perPageLength = perPageLength,
                totalLength = totalLength,
                enough = false,
                deficit = deficit,
                reason = REASON_SHORT,
                nowMs = nowMs,
            )
            return last
        }
        recorder.recordReady()
        recorder.recordEnough()
        current = MedgesealStage.Ready
        initialized = true
        last = MedgesealOut(
            perPageLength = perPageLength,
            totalLength = totalLength,
            enough = true,
            deficit = 0,
            reason = REASON_OK,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前耗材只读结果。 */
    fun state(): MedgesealOut = last

    /** 当前宿主显式状态。 */
    fun stage(): MedgesealStage = if (!initialized) MedgesealStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): MedgesealStats = recorder.snapshot()

    private fun onReset(): MedgesealOut {
        initialized = false
        current = MedgesealStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): MedgesealOut = blank(REASON_OK, nowMs)

    private fun blank(reason: String, nowMs: Long): MedgesealOut = MedgesealOut(
        perPageLength = 0,
        totalLength = 0,
        enough = false,
        deficit = 0,
        reason = reason,
        nowMs = nowMs,
    )

    private companion object {
        const val SEAL_SIDES = 2

        const val REASON_OK = "ok"
        const val REASON_SHORT = "short"
        const val REASON_ZERO = "zero"
        const val REASON_NEGATIVE = "negative"
    }
}
