package io.legado.app.core.quotecanvas.palette

/**
 * 对比度守护：fg 与 bg 对比度不达标时，沿明度轴向黑/白方向回调 fg。
 * 纯数值迭代；到达端点仍不达标则收敛退出，保留端点结果，不无限循环。
 */
object ContrastGuard {

    /** 最大迭代轮次：每步朝端点收缩 1/4，12 轮足以覆盖 0..1 明度区间。 */
    private const val MAX_ITER = 12

    /** 端点容差：明度进入 0.05 以内视为抵达黑/白端点，停止继续回调。 */
    private const val ENDPOINT = 0.05f

    /**
     * 确保配色对比度达到 minRatio。
     * 已达标原样返回；未达标时按背景明度选择方向：深底推白字、浅底推黑字。
     */
    fun ensure(p: Palette, minRatio: Float = 4.5f): Palette {
        if (p.contrastRatio() >= minRatio) return p

        val darkBg = relativeLuminance(p.bg) < 0.5f
        // 深底目标高明度（白字），浅底目标低明度（黑字）；端点即收敛边界。
        val targetL = if (darkBg) 0.95f else ENDPOINT
        var fg = p.fg

        repeat(MAX_ITER) {
            val (h, s, l) = rgbToHsl(fg)
            // 每步朝目标明度走剩余差距的 1/4：步长随接近端点而缩小，避免过冲。
            val nextL = (l + (targetL - l) * 0.25f).coerceIn(0f, 1f)
            val nextFg = hslToRgb(h, s, nextL)
            val trial = p.copy(fg = nextFg)

            if (trial.contrastRatio() >= minRatio) return trial
            fg = nextFg
            // 已到端点仍未达标：保留当前端点结果退出，不再硬调。
            if (nextL <= ENDPOINT + 1e-3f || nextL >= 0.95f - 1e-3f) return trial
        }

        return p.copy(fg = fg)
    }
}
