package io.legado.app.core.typeset.punct

/**
 * 标点挤压纯数值层：行首闭标点回缩、行尾开标点回缩、连续标点压缩。
 *
 * 单位口径：入参 `charWidth` 与返回挤压量同口径（与既有度量层一致，以字号为基准量纲，
 * 全宽 = 字号）；本层不接触 px / sp 换算。任何单件回缩量不超过半个字宽。
 * 挤压量为正值表示回收的宽度；不可挤压的标点返回 0，不抛异常。
 */
object PunctSqueeze {

    /** 单件回缩上限：半字。 */
    const val MAX_SQUEEZE_RATIO: Float = 0.5f

    /** 连续标点中每多一件额外压缩的字宽比例（四分一字）。 */
    const val CONSECUTIVE_RATIO: Float = 0.25f

    /**
     * 行首闭标点回缩：闭标点贴行首时向字怀内回缩半字；非闭标点返回 0。
     */
    fun headCloseRetract(codePoint: Int, charWidth: Float): Float {
        if (PunctClass.classify(codePoint) != Kind.CLOSE) return 0f
        return clampHalf(charWidth, charWidth * MAX_SQUEEZE_RATIO)
    }

    /**
     * 行尾开标点回缩：开标点贴行尾时向字怀内回缩半字；非开标点返回 0。
     */
    fun tailOpenRetract(codePoint: Int, charWidth: Float): Float {
        if (PunctClass.classify(codePoint) != Kind.OPEN) return 0f
        return clampHalf(charWidth, charWidth * MAX_SQUEEZE_RATIO)
    }

    /**
     * 连续标点压缩：同一段连续标点从第二件起每件压四分一字，总量不超过半字；
     * [runLength] ≤ 1 时返回 0。
     */
    fun consecutiveCompress(runLength: Int, charWidth: Float): Float {
        if (runLength <= 1 || charWidth <= 0f) return 0f
        val extra = (runLength - 1).coerceAtLeast(0)
        val raw = extra * charWidth * CONSECUTIVE_RATIO
        return clampHalf(charWidth, raw)
    }

    /** 挤压量夹在 [0, 半字]；字宽非正时回落 0。 */
    private fun clampHalf(charWidth: Float, amount: Float): Float {
        if (charWidth <= 0f) return 0f
        return amount.coerceIn(0f, charWidth * MAX_SQUEEZE_RATIO)
    }
}
