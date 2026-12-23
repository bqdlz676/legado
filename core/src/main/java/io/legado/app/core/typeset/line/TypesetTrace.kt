package io.legado.app.core.typeset.line

/**
 * 一行排版留痕：字符数、挤压次数、间距总长、修正量。
 * 纯数值快照，不可变；累计过程走 [TypesetTraceRecorder]。
 */
data class TypesetTrace(
    val charCount: Int,
    val squeezeCount: Int,
    val spacingTotal: Float,
    val correction: Float,
) {
    companion object {
        /** 空行留痕：全零。 */
        val EMPTY: TypesetTrace = TypesetTrace(0, 0, 0f, 0f)
    }
}

/**
 * 一行内逐项累计挤压 / 间距 / 修正量，结束时出 [TypesetTrace] 快照；
 * 负值入参按 0 计；不持线程、不读系统钟。
 */
class TypesetTraceRecorder(initialCharCount: Int = 0) {

    private var charCount: Int = initialCharCount.coerceAtLeast(0)
    private var squeezeCount: Int = 0
    private var spacingTotal: Float = 0f
    private var correction: Float = 0f

    /** 登记一行字符数；覆写式记录，不叠加。 */
    fun setCharCount(count: Int) {
        charCount = count.coerceAtLeast(0)
    }

    /** 记一次挤压（挤压次数 +1，回收量累入修正）。 */
    fun recordSqueeze(amount: Float) {
        squeezeCount++
        correction += amount.coerceAtLeast(0f)
    }

    /** 累加一段中西文间距。 */
    fun recordSpacing(amount: Float) {
        spacingTotal += amount.coerceAtLeast(0f)
    }

    /** 累加一笔其他修正量（悬挂 / 回缩 / 避头尾调整）。 */
    fun recordCorrection(amount: Float) {
        correction += amount.coerceAtLeast(0f)
    }

    /** 出只读快照。 */
    fun snapshot(): TypesetTrace = TypesetTrace(
        charCount = charCount,
        squeezeCount = squeezeCount,
        spacingTotal = spacingTotal,
        correction = correction,
    )
}
