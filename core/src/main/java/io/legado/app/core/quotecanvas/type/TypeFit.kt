package io.legado.app.core.quotecanvas.type

import io.legado.app.core.quotecanvas.canvas.QuoteCanvas
import kotlin.math.ceil

/**
 * 字号反解：二分搜索字号，使正文行数落在 3..8 行。
 * 纯数值二分，固定轮次收敛；不依赖随机数、系统时钟或系统字体 API。
 */
object TypeFit {

    /** 字号夹紧区间下限：低于此值可读性不足，兜底也要抬回。 */
    private const val MIN_SIZE = 18f

    /** 字号夹紧区间上限：高于此值单行塞不下足够字数，版面会散。 */
    private const val MAX_SIZE = 64f

    /** 二分固定轮次：24 轮足以在 18..64 区间收敛到亚像素精度，避免浮点死循环。 */
    private const val MAX_ITER = 24

    /**
     * 按画布可用宽高与字数反解一套字号规格。
     * 行数目标区间 3..8：行数过多说明字号偏小（向上半区搜），不足 3 行说明偏大（向下半区搜）。
     */
    fun fit(c: QuoteCanvas, textChars: Int): TypeSpec {
        val availW = (c.width - 2 * c.padding).coerceAtLeast(1)
        val availH = (c.height - 2 * c.padding).coerceAtLeast(1)

        var lo = MIN_SIZE
        var hi = MAX_SIZE
        var lastSpec = specOf((lo + hi) / 2f, availW)

        repeat(MAX_ITER) {
            val mid = (lo + hi) / 2f
            val lines = linesOf(mid, availW, textChars)
            lastSpec = specOf(mid, availW)
            when {
                // 命中目标区间：直接返回，行高=字号×1.5。
                lines in 3..8 -> return lastSpec
                // 行数 >8：字号偏小撑不开行数，向上半区搜索更大字号。
                lines > 8 -> lo = mid
                // 行数 <3：字号偏大塞不满，向下半区搜索更小字号。
                else -> hi = mid
            }
        }

        // 收敛失败兜底（极端字数/极窄画布）：取区间内最近字号夹紧，规格仍保持有效。
        val size = lastSpec.size.coerceIn(MIN_SIZE, MAX_SIZE)
        val spec = specOf(size, availW)

        // 高度溢出保护：若当前字号下总高超出可用高度，按可用高反推字号上限再夹紧。
        val maxByHeight = (availH / 1.5f).coerceIn(MIN_SIZE, MAX_SIZE)
        return if (spec.lineHeight * linesOf(spec.size, availW, textChars) > availH) {
            specOf(maxByHeight.coerceAtMost(spec.size), availW)
        } else {
            spec
        }
    }

    /** 估算给定字号下的行数：每行字数=可用宽/字号，行数=字数/每行字数，至少 1 行。 */
    private fun linesOf(size: Float, availW: Int, textChars: Int): Int {
        val cpl = (availW / size).coerceAtLeast(1f)
        val lines = ceil(textChars.toFloat() / cpl).toInt()
        return lines.coerceAtLeast(1)
    }

    /** 由字号组装规格：行高恒=字号×1.5；每行字数向下取整且至少 1。 */
    private fun specOf(size: Float, availW: Int): TypeSpec {
        val cpl = (availW / size).toInt().coerceAtLeast(1)
        return TypeSpec(size = size, lineHeight = size * 1.5f, charsPerLine = cpl)
    }
}
