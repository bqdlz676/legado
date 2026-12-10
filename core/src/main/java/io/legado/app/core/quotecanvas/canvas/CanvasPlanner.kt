package io.legado.app.core.quotecanvas.canvas

import kotlin.math.roundToInt

/**
 * 画布尺寸规划器：按字数在 3 档高度中取能容纳的最小档。
 * 纯数值计算，不读系统尺寸、不读时钟；宽度由入参给定，内边距随宽度 6% 取整。
 */
object CanvasPlanner {

    /** 档位字符阈值：≤120 走档一，≤320 走档二，其余走档三；覆盖短引、中引、长引三种版面。 */
    private val TIER_CHARS = intArrayOf(120, 320)

    /** 各档相对画幅基准高度的倍数：字数越多档位越高，画布只向上撑高、不压扁。 */
    private val TIER_HEIGHT = floatArrayOf(1.0f, 1.45f, 1.9f)

    /** 内边距占宽度比例 6%：左右各留呼吸边距，避免文字贴边；取整后供排版层直接使用。 */
    private const val PADDING_RATIO = 0.06f

    /**
     * 规划一块引文画布。
     * @param textChars 引文正文字数（极端 ≤0 时按最低档处理，不崩溃）
     * @param style 画幅比例档位
     * @param baseWidth 基准宽度，默认 1080；下限 320 防止窄到不可排版
     */
    fun plan(textChars: Int, style: CanvasStyle, baseWidth: Int = 1080): QuoteCanvas {
        val width = baseWidth.coerceAtLeast(320)
        // 6% 内边距四舍五入取整：保证左右边距对称且为整数 px。
        val padding = (width * PADDING_RATIO).roundToInt()

        // 基准高度由画幅比例反推：高竖版比例小 → 基准高度大。
        val baseHeight = width / CanvasStyle.toAspect(style)

        // 三档选最小可容纳档：字数越多档位越高，档位倍数逐级抬升高度。
        val tier = when {
            textChars <= TIER_CHARS[0] -> 0
            textChars <= TIER_CHARS[1] -> 1
            else -> 2
        }
        val height = (baseHeight * TIER_HEIGHT[tier]).roundToInt()
            .coerceAtLeast(width)

        return QuoteCanvas(width = width, height = height, padding = padding)
    }
}
