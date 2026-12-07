package io.legado.app.core.host.medgeblank

/**
 * 切工艺空态宿主（纯 JVM 整数几何，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 页宽、孔数或封边宽为负：进 Failed 态，记非法输入。
 * - 三项全为正：进 Ready 态，记无空态。
 * - 同时两项及以上为零：进 Degraded 态，记复合空态，按页宽优先取首要类别。
 * - 仅一项为零：进 Empty 态，给出对应文案键与建议。
 */
class MedgeblankHost {

    private val recorder = MedgeblankStatsRecorder()

    private var initialized = false
    private var current: MedgeblankStage = MedgeblankStage.Empty
    private var last: MedgeblankOut = blankState(0L)

    /** 投递一个空态分类事件，返回文案与建议结果。 */
    fun accept(event: MedgeblankEvent): MedgeblankOut = when (event) {
        is MedgeblankEvent.Classify -> classify(
            pageWidth = event.pageWidth,
            holeCount = event.holeCount,
            sealWidth = event.sealWidth,
            nowMs = event.nowMs,
        )

        MedgeblankEvent.Reset -> onReset()
    }

    /** 上报页宽、孔数与封边宽，返回空态文案键、建议与零值项数。 */
    fun classify(
        pageWidth: Int,
        holeCount: Int,
        sealWidth: Int,
        nowMs: Long,
    ): MedgeblankOut {
        recorder.recordEvent()
        if (pageWidth < 0 || holeCount < 0 || sealWidth < 0) {
            recorder.recordFailed()
            recorder.recordNegativeInput()
            current = MedgeblankStage.Failed
            initialized = true
            last = blank(REASON_NEGATIVE, nowMs)
            return last
        }
        val zeroCount = zeroCount(pageWidth, holeCount, sealWidth)
        if (zeroCount == 0) {
            recorder.recordReady()
            current = MedgeblankStage.Ready
            initialized = true
            last = MedgeblankOut(
                kind = BlankKind.None,
                copyKey = "",
                suggestion = "",
                zeroCount = 0,
                reason = REASON_OK,
                nowMs = nowMs,
            )
            return last
        }
        val primary = pickPrimary(pageWidth, holeCount, sealWidth)
        if (zeroCount >= 2) {
            recorder.recordDegraded()
            recorder.recordCompound()
            current = MedgeblankStage.Degraded
            initialized = true
            last = MedgeblankOut(
                kind = primary,
                copyKey = copyKeyFor(primary),
                suggestion = suggestionFor(primary),
                zeroCount = zeroCount,
                reason = REASON_COMPOUND,
                nowMs = nowMs,
            )
            return last
        }
        recorder.recordEmpty()
        recordKind(primary)
        current = MedgeblankStage.Empty
        initialized = true
        last = MedgeblankOut(
            kind = primary,
            copyKey = copyKeyFor(primary),
            suggestion = suggestionFor(primary),
            zeroCount = zeroCount,
            reason = REASON_ZERO,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前空态只读结果。 */
    fun state(): MedgeblankOut = last

    /** 当前宿主显式状态。 */
    fun stage(): MedgeblankStage = if (!initialized) MedgeblankStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): MedgeblankStats = recorder.snapshot()

    private fun zeroCount(pageWidth: Int, holeCount: Int, sealWidth: Int): Int {
        var count = 0
        if (pageWidth == 0) count++
        if (holeCount == 0) count++
        if (sealWidth == 0) count++
        return count
    }

    private fun pickPrimary(pageWidth: Int, holeCount: Int, sealWidth: Int): BlankKind = when {
        pageWidth == 0 -> BlankKind.PageWidthZero
        holeCount == 0 -> BlankKind.HoleCountZero
        else -> BlankKind.SealWidthZero
    }

    private fun copyKeyFor(kind: BlankKind): String = when (kind) {
        BlankKind.PageWidthZero -> KEY_PAGE_WIDTH
        BlankKind.HoleCountZero -> KEY_HOLE_COUNT
        BlankKind.SealWidthZero -> KEY_SEAL_WIDTH
        BlankKind.None -> ""
    }

    private fun suggestionFor(kind: BlankKind): String = when (kind) {
        BlankKind.PageWidthZero -> SUGGEST_PAGE_WIDTH
        BlankKind.HoleCountZero -> SUGGEST_HOLE_COUNT
        BlankKind.SealWidthZero -> SUGGEST_SEAL_WIDTH
        BlankKind.None -> ""
    }

    private fun recordKind(kind: BlankKind) {
        when (kind) {
            BlankKind.PageWidthZero -> recorder.recordPageZero()
            BlankKind.HoleCountZero -> recorder.recordHoleZero()
            BlankKind.SealWidthZero -> recorder.recordSealZero()
            BlankKind.None -> Unit
        }
    }

    private fun onReset(): MedgeblankOut {
        initialized = false
        current = MedgeblankStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): MedgeblankOut = blank(REASON_OK, nowMs)

    private fun blank(reason: String, nowMs: Long): MedgeblankOut = MedgeblankOut(
        kind = BlankKind.None,
        copyKey = "",
        suggestion = "",
        zeroCount = 0,
        reason = reason,
        nowMs = nowMs,
    )

    private companion object {
        const val KEY_PAGE_WIDTH = "medge.blank.page_width_zero"
        const val KEY_HOLE_COUNT = "medge.blank.hole_count_zero"
        const val KEY_SEAL_WIDTH = "medge.blank.seal_width_zero"

        const val SUGGEST_PAGE_WIDTH = "请先填入页面宽度再核算切边尺寸"
        const val SUGGEST_HOLE_COUNT = "请补充装订孔数量后再排列孔位"
        const val SUGGEST_SEAL_WIDTH = "请设置封边宽度以核算耗材总长"

        const val REASON_OK = "ok"
        const val REASON_COMPOUND = "compound"
        const val REASON_ZERO = "zero"
        const val REASON_NEGATIVE = "negative"
    }
}
