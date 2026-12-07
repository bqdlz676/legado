package io.legado.app.core.host.numbrand

/**
 * 藏书编号烫印排版宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 换算口径：
 * - 位数必须不小于 1；小于 1 按空态处理，进 Empty 态，不臆造编号。
 * - 字号必须大于 0；小于等于 0 按非法处理，进 Failed 态。
 * - 单字 advance 取字号的六成（整数截断）；总宽 = 位数 × 单字宽。
 * - 总宽超版心时按版心宽度反推可容纳字号，下限钳到 [MIN_SIZE]；缩印后仍超版心
 *   则保留超宽标记，不继续猜测二次缩印。
 */
class NumbrandHost {

    private val recorder = NumbrandStatsRecorder()

    private var initialized = false
    private var last: BrandState = BrandState(0, 0, 0, 0, 0, 0, 0, false, 0, "")
    private var lastMark: BrandMark = BrandMark.OK

    /** 投递一个排版事件，返回排版只读快照。 */
    fun accept(event: BrandEvent): BrandState = when (event) {
        is BrandEvent.Layout -> layout(event.digitCount, event.fontSize, event.nowMs)
        is BrandEvent.Reset -> onReset()
    }

    /** 按位数与字号计算文字总宽、起始 x 与缩印建议。 */
    fun layout(digitCount: Int, fontSize: Int, nowMs: Long): BrandState {
        recorder.recordLayout(nowMs)
        if (digitCount <= MIN_DIGITS) {
            recorder.recordEmpty()
            initialized = true
            lastMark = BrandMark.EMPTY
            last = BrandState(
                rawDigits = digitCount,
                rawSize = fontSize,
                digits = 0,
                size = 0,
                digitWidth = 0,
                totalWidth = 0,
                startX = 0,
                overPanel = false,
                suggestedSize = 0,
                reason = "digit count empty",
            )
            return last
        }
        if (fontSize <= 0) {
            recorder.recordInvalid()
            initialized = true
            lastMark = BrandMark.INVALID
            last = BrandState(
                rawDigits = digitCount,
                rawSize = fontSize,
                digits = digitCount,
                size = 0,
                digitWidth = 0,
                totalWidth = 0,
                startX = 0,
                overPanel = false,
                suggestedSize = 0,
                reason = "font size invalid",
            )
            return last
        }
        val rawDigitWidth = fontSize * DIGIT_RATIO / ADVANCE_BASE
        val rawTotalWidth = digitCount * rawDigitWidth
        val over = rawTotalWidth > PANEL_WIDTH
        val resolvedSize = if (over) {
            val fitDenominator = digitCount * DIGIT_RATIO
            val fitSize = if (fitDenominator == 0) MIN_SIZE else PANEL_WIDTH * ADVANCE_BASE / fitDenominator
            fontSize.coerceAtMost(fitSize).coerceAtLeast(MIN_SIZE)
        } else {
            fontSize
        }
        val digitWidth = resolvedSize * DIGIT_RATIO / ADVANCE_BASE
        val totalWidth = digitCount * digitWidth
        val startX = (PANEL_WIDTH - totalWidth).coerceAtLeast(0)
        initialized = true
        lastMark = if (over) BrandMark.SHRUNK else BrandMark.OK
        if (over) {
            recorder.recordShrunk()
        }
        last = BrandState(
            rawDigits = digitCount,
            rawSize = fontSize,
            digits = digitCount,
            size = resolvedSize,
            digitWidth = digitWidth,
            totalWidth = totalWidth,
            startX = startX,
            overPanel = over,
            suggestedSize = resolvedSize,
            reason = "",
        )
        return last
    }

    /** 当前排版只读快照。 */
    fun state(): BrandState = last

    /** 当前宿主显式状态。 */
    fun stage(): BrandStage = when {
        !initialized -> BrandStage.Empty
        lastMark == BrandMark.EMPTY -> BrandStage.Empty
        lastMark == BrandMark.INVALID -> BrandStage.Failed
        lastMark == BrandMark.SHRUNK -> BrandStage.Degraded
        else -> BrandStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): NumbrandStats = recorder.snapshot()

    private fun onReset(): BrandState {
        initialized = false
        lastMark = BrandMark.OK
        last = BrandState(0, 0, 0, 0, 0, 0, 0, false, 0, "")
        return last
    }

    private companion object {
        const val MIN_DIGITS: Int = 1
        const val MIN_SIZE: Int = 10
        const val PANEL_WIDTH: Int = 240
        const val DIGIT_RATIO: Int = 60
        const val ADVANCE_BASE: Int = 100
    }
}
