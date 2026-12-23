package io.legado.app.core.timeline.label

import kotlin.math.max

/**
 * 标签尺寸估算（纯计算对象，纯 JVM）。
 *
 * 为什么独立成件：宽度估算口径（全角 1em、拉丁数字 0.55em、空白 0.3em）是避让器的几何
 * 输入，单独成件便于单测锁死字符宽表，避免避让用的尺寸与上层排版用的尺寸两套口径。
 * 本件不测量真实字体，只给确定性字符宽估算；真实字体排印归接线层。
 */
object LabelMetrics {

    /** 行高系数：单行标签高度 = 字号 × 该系数，留出行间呼吸量。 */
    const val LINE_HEIGHT_FACTOR: Double = 1.35

    /** 全角字符占字号的比例（汉字 / 全角符号）。 */
    const val FULL_WIDTH_RATIO: Double = 1.0

    /** 拉丁字母与数字占字号的比例。 */
    const val ASCII_RATIO: Double = 0.55

    /** 空白字符占字号的比例。 */
    const val SPACE_RATIO: Double = 0.3

    /** 其他窄符号（标点、希腊字母等）占字号的比例兜底。 */
    const val OTHER_RATIO: Double = 0.5

    /**
     * 单字符估算宽度（像素）。
     *
     * 宽表顺序：先判全角 CJK 与全角符号区，再判空白，再判拉丁数字字母，其余按窄符号兜底。
     */
    fun charWidth(ch: Char, fontSize: Double): Double {
        val size = max(0.0, fontSize)
        return when {
            isFullWidth(ch) -> size * FULL_WIDTH_RATIO
            ch.isWhitespace() -> size * SPACE_RATIO
            ch.isLetterOrDigit() -> size * ASCII_RATIO
            else -> size * OTHER_RATIO
        }
    }

    /** 文案估算宽度：逐字符求和；空文案宽 0。 */
    fun textWidth(text: String, fontSize: Double): Double {
        if (text.isEmpty()) return 0.0
        var sum = 0.0
        for (ch in text) sum += charWidth(ch, fontSize)
        return sum
    }

    /** 单行标签高度：字号 × [LINE_HEIGHT_FACTOR]；字号负向钳 0。 */
    fun lineHeight(fontSize: Double): Double = max(0.0, fontSize) * LINE_HEIGHT_FACTOR

    /** 估算标签盒子：宽度取文案宽，高度取单行行高。 */
    fun estimateBox(text: String, fontSize: Double): LabelBox =
        LabelBox(width = textWidth(text, fontSize), height = lineHeight(fontSize))

    /**
     * 全角判定：覆盖 CJK 统一表意、扩展 A、CJK 符号区、全角拉丁符号区。
     *
     * 为什么按码位区间判：`Char.isLetter` 对部分全角标点也会返回真，混在拉丁宽里会估偏；
     * 码位区间是确定性口径，同字符两次估算一致。
     */
    private fun isFullWidth(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3000..0x303F ||
            code in 0xFF00..0xFFEF
    }
}

/**
 * 标签估算盒子（不可变纯数据）。
 *
 * @param width 估算宽度（像素）
 * @param height 估算高度（像素）
 */
data class LabelBox(val width: Double, val height: Double)
