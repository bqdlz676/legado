package io.legado.app.core.quotecanvas.canvas

/**
 * 画布高度追加器：在既有画布上按行高追加 extraLines 行。
 * 规则：只增不减；extraLines ≤ 0 或 lineHeight ≤ 0 时原样返回，避免把已有内容裁掉。
 */
object CanvasFitter {

    /**
     * 追加行高后的新画布。
     * @param extraLines 需要追加的行数；非正时视为无追加，原样返回
     * @param lineHeight 单行行高（px）；非正时不追加，防止出现负高度
     */
    fun grow(c: QuoteCanvas, extraLines: Int, lineHeight: Int): QuoteCanvas {
        if (extraLines <= 0 || lineHeight <= 0) return c
        return c.copy(height = c.height + extraLines * lineHeight)
    }
}
