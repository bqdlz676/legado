package io.legado.app.core.host.craneblank

/**
 * 鹤纹空态收口状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 收口口径：翼展为零、颈长为零落 Empty；羽数非法落 Failed；
 * 每类空态绑定稳定文案键与建议文案键，供壳层取展示与补救文案。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class CraneBlankHost {

    /** 当前收口结果（不可变，外部只读）。 */
    var state: CraneBlankResult = CraneBlankResult(
        blankKind = BlankKind.NONE,
        copyKey = "",
        advice = "",
        nowMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CraneBlankStage = CraneBlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CraneBlankMark = CraneBlankMark.NONE
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CraneBlankStats = CraneBlankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: CraneBlankEvent): CraneBlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CraneBlankEvent.WingspanZero -> onWingspanZero(event)
            is CraneBlankEvent.FeatherIllegal -> onFeatherIllegal(event)
            is CraneBlankEvent.NeckZero -> onNeckZero(event)
            CraneBlankEvent.Reset -> onReset()
        }
    }

    private fun onWingspanZero(e: CraneBlankEvent.WingspanZero): CraneBlankResult {
        stats = stats.copy(
            emptyCount = stats.emptyCount + 1,
            wingspanZeroCount = stats.wingspanZeroCount + 1,
        )
        lastMark = CraneBlankMark.WINGSPAN_ZERO
        lastHint = COPY_WINGSPAN_ZERO
        reasonCode = 0
        state = CraneBlankResult(
            blankKind = BlankKind.WINGSPAN_ZERO,
            copyKey = COPY_WINGSPAN_ZERO,
            advice = ADVICE_WINGSPAN,
            nowMs = e.nowMs,
        )
        stage = CraneBlankStage.Empty
        return state
    }

    private fun onFeatherIllegal(e: CraneBlankEvent.FeatherIllegal): CraneBlankResult {
        stats = stats.copy(
            invalidCount = stats.invalidCount + 1,
            featherIllegalCount = stats.featherIllegalCount + 1,
        )
        lastMark = CraneBlankMark.FEATHER_ILLEGAL
        lastHint = COPY_FEATHER_ILLEGAL
        reasonCode = CODE_ILLEGAL_FEATHER
        state = CraneBlankResult(
            blankKind = BlankKind.FEATHER_ILLEGAL,
            copyKey = COPY_FEATHER_ILLEGAL,
            advice = ADVICE_FEATHER,
            nowMs = e.nowMs,
        )
        stage = CraneBlankStage.Failed
        return state
    }

    private fun onNeckZero(e: CraneBlankEvent.NeckZero): CraneBlankResult {
        stats = stats.copy(
            emptyCount = stats.emptyCount + 1,
            neckZeroCount = stats.neckZeroCount + 1,
        )
        lastMark = CraneBlankMark.NECK_ZERO
        lastHint = COPY_NECK_ZERO
        reasonCode = 0
        state = CraneBlankResult(
            blankKind = BlankKind.NECK_ZERO,
            copyKey = COPY_NECK_ZERO,
            advice = ADVICE_NECK,
            nowMs = e.nowMs,
        )
        stage = CraneBlankStage.Empty
        return state
    }

    private fun onReset(): CraneBlankResult {
        state = CraneBlankResult(
            blankKind = BlankKind.NONE,
            copyKey = "",
            advice = "",
            nowMs = 0L,
        )
        stage = CraneBlankStage.Empty
        reasonCode = 0
        lastMark = CraneBlankMark.NONE
        lastHint = ""
        return state
    }

    companion object {
        private const val COPY_WINGSPAN_ZERO = "craneblank-wingspan-zero"
        private const val COPY_FEATHER_ILLEGAL = "craneblank-feather-illegal"
        private const val COPY_NECK_ZERO = "craneblank-neck-zero"
        private const val ADVICE_WINGSPAN = "craneblank-advice-wingspan"
        private const val ADVICE_FEATHER = "craneblank-advice-feather"
        private const val ADVICE_NECK = "craneblank-advice-neck"

        const val CODE_ILLEGAL_FEATHER = 1
    }
}
