package io.legado.app.core.text.layout.register

/**
 * 对位修正回执：在原标记上施加钳定后的位移，产出新标记。
 *
 * 〔钳制口径〕可注入最大位移按轴钳到 ±[maxShiftPx]：对位修正不许无限拉，
 * 拉过量说明版面本身刻歪 / 纸偏，硬拉只会把字拉出形；越限标 [capped] 留痕。
 *
 * 〔值语义〕返回的是新标记，原标记字段不动；修正量为 0 标 [noop]。
 *
 * 〔回落口径〕maxShiftPx ≤0 回落一个字号 [charSizePx] 并标 assumed；
 * 不设上限的修正会把整版位移照单全收，与「可注入偏移」口径相悖。
 *
 * @property mark 修正后新标记；原标记不就地改。
 * @property shiftX 实际施加的横向修正（钳后，px）。
 * @property shiftY 实际施加的纵向修正（钳后，px）。
 * @property capped 原始位移任一轴越最大位移被压回。
 * @property noop 原始修正量两轴皆为 0。
 * @property invalid 原标记坏或位移上限坏参。
 * @property assumed 位移上限坏参回落字号的留痕。
 */
data class CorrectedMark(
    val mark: PlateMark,
    val shiftX: Double,
    val shiftY: Double,
    val capped: Boolean,
    val noop: Boolean,
    val invalid: Boolean,
    val assumed: Boolean,
) {

    companion object {

        /**
         * 给修正量：[charSizePx] 为 maxShiftPx 坏参时的回落基准（一个 em）。
         */
        fun correct(
            mark: PlateMark,
            dx: Double,
            dy: Double,
            maxShiftPx: Double,
            charSizePx: Double = RegisterTolerance.DEFAULT_CHAR_SIZE,
        ): CorrectedMark {
            val shiftInvalid = !(maxShiftPx > 0.0)
            val resolvedMax = when {
                !shiftInvalid -> maxShiftPx
                charSizePx > 0.0 -> charSizePx
                else -> RegisterTolerance.DEFAULT_CHAR_SIZE
            }
            val assumed = shiftInvalid

            val rawX = if (dx.isFinite()) dx else 0.0
            val rawY = if (dy.isFinite()) dy else 0.0
            val clampedX = rawX.coerceIn(-resolvedMax, resolvedMax)
            val clampedY = rawY.coerceIn(-resolvedMax, resolvedMax)
            val capped = clampedX != rawX || clampedY != rawY
            val noop = rawX == 0.0 && rawY == 0.0

            val corrected = mark.copy(
                x = mark.x + clampedX,
                y = mark.y + clampedY,
            )
            return CorrectedMark(
                mark = corrected,
                shiftX = clampedX,
                shiftY = clampedY,
                capped = capped,
                noop = noop,
                invalid = mark.invalid || shiftInvalid,
                assumed = assumed,
            )
        }
    }
}
