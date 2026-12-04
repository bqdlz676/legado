package io.legado.app.core.a2.margin2

import kotlin.math.min

/**
 * 页边距（纯 JVM 内核，零平台依赖）。
 * 为什么边距与安全区分件：边距是用户设定的纸面留白，安全区是系统挖孔 / 手势带的扣减；
 * 一个按版心压缩、一个按物理屏扣减，几何口径不同，混件会让压缩比与扣减量互相覆盖。
 */
object Edge {

    /** 非法边距归默认值（px）；默认取常模阅读留白，不冒充设备实测边距。 */
    const val DEFAULT_MARGIN: Float = 16f

    /**
     * 四边边距回执（不可变纯数据）。
     * @param top 上边距。
     * @param bottom 下边距。
     * @param left 左边距。
     * @param right 右边距。
     * @param overfull 四边总和超出版心宽 / 高。
     * @param scaled 超版心后四边已按同一比例压缩到版心内。
     * @param invalid 任一边距非有限或为负，或版心尺寸非正；四边已归默认。
     */
    data class Edges(
        val top: Float,
        val bottom: Float,
        val left: Float,
        val right: Float,
        val overfull: Boolean,
        val scaled: Boolean,
        val invalid: Boolean,
    )

    /**
     * 收口边距校验与压缩。
     * @param top 上边距；负 / 非有限判 [Edges.invalid]。
     * @param bottom 下边距。
     * @param left 左边距。
     * @param right 右边距。
     * @param contentWidth 版心宽（px）；≤0 判 [Edges.invalid]。
     * @param contentHeight 版心高（px）；≤0 判 [Edges.invalid]。
     */
    fun resolve(
        top: Float,
        bottom: Float,
        left: Float,
        right: Float,
        contentWidth: Float,
        contentHeight: Float,
    ): Edges {
        val badMargin = !top.isFinite() || !bottom.isFinite() || !left.isFinite() || !right.isFinite() ||
            top < 0f || bottom < 0f || left < 0f || right < 0f
        val badPage = !contentWidth.isFinite() || !contentHeight.isFinite() ||
            contentWidth <= 0f || contentHeight <= 0f
        if (badMargin || badPage) {
            return Edges(
                top = DEFAULT_MARGIN, bottom = DEFAULT_MARGIN,
                left = DEFAULT_MARGIN, right = DEFAULT_MARGIN,
                overfull = false, scaled = false, invalid = true,
            )
        }

        val horizontal = left + right
        val vertical = top + bottom
        val overfull = horizontal > contentWidth || vertical > contentHeight
        if (!overfull) {
            return Edges(top, bottom, left, right, overfull = false, scaled = false, invalid = false)
        }

        // 横向 / 纵向各自算可用压缩比，取较小值保证两向都进版心；同比例压缩避免单边被挤变形。
        val hRatio = if (horizontal > 0f) contentWidth / horizontal else 1f
        val vRatio = if (vertical > 0f) contentHeight / vertical else 1f
        val ratio = min(hRatio, vRatio).coerceAtMost(1f)
        return Edges(
            top = top * ratio, bottom = bottom * ratio,
            left = left * ratio, right = right * ratio,
            overfull = true, scaled = true, invalid = false,
        )
    }
}
