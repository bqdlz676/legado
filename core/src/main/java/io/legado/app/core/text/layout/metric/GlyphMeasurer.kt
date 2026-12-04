package io.legado.app.core.text.layout.metric

/**
 * 码点宽度测量器：把一个字在指定字号下的实际宽度（与字号同量纲）交给出入方实现。
 *
 * 为什么留接口而不直接调平台画布：排版内核只吃纯 JVM 算法，不绑定 Android Paint；
 * 同一字在楷/宋/黑下宽窄不同，由上层拿到可用字体后注入测量实现，本包不猜字体。
 */
interface GlyphMeasurer {

    /**
     * 返回 [codePoint] 在 [fontSize] 下的宽度；实现必须自行处理缺字回退，不得抛空指针。
     * 宽度为负视为实现异常，调用方回退到内置表口径。
     */
    fun widthOf(codePoint: Int, fontSize: Float): Float

    /**
     * 是否为保守兜底实现。统计层据此计数「兜底次数」：非兜底测量器出的数才算实测。
     */
    val isFallback: Boolean
        get() = false

    /**
     * 保守兜底：测量器缺失时，未知字一律按全宽 = 字号。
     *
     * 为什么宁可松不排错：若未知字按半宽估，等宽 CJK 会被挤进行内，行放不下的字
     * 被推到下一行，产生孤行、断字错位；全宽保守估只会让行排得略松（西文行偏空），
     * 行序与分页不会错——代价是留白，不是排版事故。
     */
    object Conservative : GlyphMeasurer {
        override val isFallback: Boolean
            get() = true

        override fun widthOf(codePoint: Int, fontSize: Float): Float = fontSize
    }
}
