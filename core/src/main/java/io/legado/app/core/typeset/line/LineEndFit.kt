package io.legado.app.core.typeset.line

/**
 * 行末容纳回执：[free] 为剩余净宽（可为负数）；[fits] 为是否塞得下；
 * [overflow] 为溢出量（塞不下时为正，塞下时为 0）。
 */
data class FitResult(
    val free: Float,
    val fits: Boolean,
    val overflow: Float,
)

/**
 * 行末能否再塞下一个字符：计入字符宽、尾随间距与既有挤压回收量。
 *
 * 口径：可用宽 = 剩余宽 + 挤压回收；所需宽 = 字宽 + 尾随间距；
 * 净宽为负即溢出，溢出量取绝对值。所有入参同单位，本层不做换算，不抛异常。
 */
object LineEndFit {

    /**
     * @param remainingWidth 行内剩余可排宽
     * @param charWidth 下一个字符的宽
     * @param trailingSpacing 该字符左侧需补的中西文间距
     * @param squeezeRecovery 本行既有挤压回收的宽（回缩 / 压缩）
     */
    fun assess(
        remainingWidth: Float,
        charWidth: Float,
        trailingSpacing: Float,
        squeezeRecovery: Float = 0f,
    ): FitResult {
        val available = remainingWidth.coerceAtLeast(0f) + squeezeRecovery.coerceAtLeast(0f)
        val required = charWidth.coerceAtLeast(0f) + trailingSpacing.coerceAtLeast(0f)
        val free = available - required
        return FitResult(
            free = free,
            fits = free >= 0f,
            overflow = if (free < 0f) -free else 0f,
        )
    }
}
