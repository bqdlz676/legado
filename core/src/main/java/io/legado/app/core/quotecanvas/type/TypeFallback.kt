package io.legado.app.core.quotecanvas.type

/**
 * 字号兜底：极端字数/反解失败时恒返回一套有效规格。
 * 不抛异常、不返回零值；charsPerLine 非正时退化为每行 1 字，避免除零与空规格。
 */
object TypeFallback {

    /** 兜底字号：32px 为中性阅读字号，行高 48px（×1.5），在常见画幅下都可读。 */
    private const val FALLBACK_SIZE = 32f

    /**
     * 按每行字数生成兜底规格。
     * @param charsPerLine 每行字数；≤0 时按 1 处理，保证规格字段恒为正。
     */
    fun default(charsPerLine: Int): TypeSpec {
        val cpl = charsPerLine.coerceAtLeast(1)
        return TypeSpec(
            size = FALLBACK_SIZE,
            lineHeight = FALLBACK_SIZE * 1.5f,
            charsPerLine = cpl
        )
    }
}
