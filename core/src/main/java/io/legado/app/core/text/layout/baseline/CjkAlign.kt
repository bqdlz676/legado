package io.legado.app.core.text.layout.baseline

import kotlin.math.abs
import kotlin.math.sign

/**
 * 中西混排基线对齐：汉字方块相对西文基线的垂直偏移。
 *
 * 口径：西文视觉中线取 xHeight 上缘与基线的中点（xHeight/2，基线以上）；汉字按 em 方块居中，
 * 方块中心相对自身基线为 cjkSizePx/2。两中心对齐，偏移 = 西文中线 − 汉字方块中心；
 * 正号表示汉字基线抬向西文基线之上。为什么对齐中线而不是基线：汉字是方块、西文有升部降部，
 * 按外包框顶 / 底对齐会让整行中文浮起或沉下去，字腰不齐。
 *
 * 边界：可注入偏移上限默认取西文 descent（基线以下余量）；超出上限按 ±上限钳回并标 [CjkShift.excess]。
 * 无效字体盒或缺损字号不给偏移，记 0，不拿缺损度量推算。
 */
object CjkAlign {

    /**
     * 算汉字相对西文基线的偏移。
     *
     * @param box 西文字体盒；[FontBox.invalid] 时返零偏移。
     * @param cjkSizePx 汉字 em 方块边长（px）。
     * @param maxShiftPx 可注入偏移上限（px）；默认 descent。
     */
    fun shift(box: FontBox, cjkSizePx: Float, maxShiftPx: Float = box.descent): CjkShift {
        if (box.invalid || cjkSizePx <= 0f) {
            return CjkShift(offsetPx = 0f, requestedPx = 0f, excess = false)
        }
        val westernCenter = box.xHeight / 2f
        val cjkCenter = cjkSizePx / 2f
        val requested = westernCenter - cjkCenter
        val limit = maxShiftPx.coerceAtLeast(0f)
        val excess = abs(requested) > limit
        val offset = if (excess) requested.sign * limit else requested
        return CjkShift(offsetPx = offset, requestedPx = requested, excess = excess)
    }
}

/**
 * @property offsetPx 落位偏移（px，正=向上）；超限已钳到 ±上限。
 * @property requestedPx 钳制前原始偏移，供诊断与上层换字号阶。
 * @property excess 原始偏移绝对值已超可注入上限。
 */
data class CjkShift(
    val offsetPx: Float,
    val requestedPx: Float,
    val excess: Boolean,
)
