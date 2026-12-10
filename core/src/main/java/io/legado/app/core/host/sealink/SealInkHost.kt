package io.legado.app.core.host.sealink

/**
 * 纸色朱色叠加迁移器（纯 JVM，可单测；不读系统钟、不做 IO、不碰平台类型）。
 *
 * 判定口径：
 * - 纸色 / 朱色 alpha 为 0 视为非法，落 Failed；覆率 0–1000，越界夹紧记 Degraded。
 * - 通道混合 = (覆率·朱 + (1000-覆率)·纸) / 1000；亮度 = (R·299 + G·587 + B·114) / 1000。
 * - 对比度差 = 纸亮与朱亮之差绝对值；亮度低于 96 记偏暗，低于 128 记需提亮。
 */
class SealInkHost {

    /** 当前叠加结果（不可变，外部只读）。 */
    var state: InkResult = InkResult(
        blended = 0,
        paperLuma = 0,
        sealLuma = 0,
        contrast = 0,
        dark = false,
        brightenNeeded = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: InkStage = InkStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkMark = InkMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件携带的时间锚；Host 不读系统钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SealInkStats = SealInkStats.Empty
        private set

    private var configured: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkEvent): InkResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkEvent.Mix -> onMix(event)
            is InkEvent.Reset -> onReset()
        }
    }

    private fun onMix(e: InkEvent.Mix): InkResult {
        if (stage == InkStage.Failed) {
            return reject()
        }
        if (!isValid(e.paper) || !isValid(e.seal)) {
            fail("invalid-color")
            return state
        }
        var clamped = false
        val coverAdj = e.cover.coerceIn(COVER_MIN, COVER_MAX)
        if (coverAdj != e.cover) {
            clamped = true
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "cover-clamped"
        } else {
            lastHint = ""
        }
        val paperLuma = luma(e.paper)
        val sealLuma = luma(e.seal)
        val contrast = abs(paperLuma - sealLuma)
        val outA = blend(coverAdj, alpha(e.seal), alpha(e.paper))
        val outR = blend(coverAdj, red(e.seal), red(e.paper))
        val outG = blend(coverAdj, green(e.seal), green(e.paper))
        val outB = blend(coverAdj, blue(e.seal), blue(e.paper))
        val blended = pack(outA, outR, outG, outB)
        val outLuma = lumaOf(outR, outG, outB)
        val dark = outLuma < DARK_MIN
        val brighten = outLuma < BRIGHTEN_MIN
        state = InkResult(
            blended = blended,
            paperLuma = paperLuma,
            sealLuma = sealLuma,
            contrast = contrast,
            dark = dark,
            brightenNeeded = brighten,
        )
        configured = true
        reasonCode = 0
        lastEventMs = e.nowMs
        if (dark) {
            stats = stats.copy(darkCount = stats.darkCount + 1)
        }
        if (brighten) {
            stats = stats.copy(brightenCount = stats.brightenCount + 1)
        }
        lastMark = when {
            clamped -> InkMark.CLAMPED
            brighten -> InkMark.BRIGHTEN
            dark -> InkMark.DARK
            else -> InkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): InkResult {
        state = InkResult(blended = 0, paperLuma = 0, sealLuma = 0, contrast = 0, dark = false, brightenNeeded = false)
        configured = false
        degraded = false
        stage = InkStage.Empty
        reasonCode = 0
        lastMark = InkMark.PLAIN
        lastHint = ""
        lastEventMs = 0
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == InkStage.Failed) {
            return
        }
        stage = when {
            !configured -> InkStage.Empty
            degraded -> InkStage.Degraded
            else -> InkStage.Ready
        }
    }

    private fun reject(): InkResult {
        lastMark = InkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(hint: String) {
        reasonCode = CODE_INVALID_INPUT
        stage = InkStage.Failed
        lastMark = InkMark.INVALID
        lastHint = hint
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun isValid(color: Int): Boolean = alpha(color) != 0

    private fun alpha(color: Int): Int = (color ushr 24) and 0xff

    private fun red(color: Int): Int = (color ushr 16) and 0xff

    private fun green(color: Int): Int = (color ushr 8) and 0xff

    private fun blue(color: Int): Int = color and 0xff

    private fun luma(color: Int): Int = lumaOf(red(color), green(color), blue(color))

    private fun lumaOf(r: Int, g: Int, b: Int): Int = (r * LUMA_R + g * LUMA_G + b * LUMA_B) / DIV

    private fun blend(cover: Int, seal: Int, paper: Int): Int =
        if (DIV == 0) 0 else (cover * seal + (DIV - cover) * paper) / DIV

    private fun pack(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun abs(x: Int): Int = if (x < 0) -x else x

    companion object {
        const val COVER_MIN = 0
        const val COVER_MAX = 1000
        const val DIV = 1000
        const val DARK_MIN = 96
        const val BRIGHTEN_MIN = 96
        const val LUMA_R = 299
        const val LUMA_G = 587
        const val LUMA_B = 114
        const val CODE_INVALID_INPUT = 1
    }
}
