package io.legado.app.ui2.typo.adjust

/**
 * 版心宽度：不超过 34em 的阅读舒适宽度，超宽屏不拉满整屏；窄屏退回整屏宽。
 * 纯函数，可单测。输入非法（屏宽 / 密度 ≤0）时返回 0 兜底，不抛异常。
 */
fun readableWidthPx(screenWidthPx: Int, density: Float): Int {
    if (screenWidthPx <= 0 || density <= 0f) return 0
    val capPx = MAX_EM * BODY_FONT_SP * density
    return minOf(screenWidthPx, capPx.toInt()).coerceAtLeast(0)
}

/** 正文基准字号（sp），与 TypeScale 正文基准保持一致。 */
private const val BODY_FONT_SP = 16f

/** 版心宽度上限：34em。 */
private const val MAX_EM = 34f
