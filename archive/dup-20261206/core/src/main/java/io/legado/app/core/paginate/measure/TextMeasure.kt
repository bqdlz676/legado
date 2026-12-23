package io.legado.app.core.paginate.measure

/**
 * 字符串宽度测量代理：逐字累加注入度量，不持字体、不做字距与排版折行。
 *
 * 〔代理对口径〕Kotlin [String] 按 UTF-16 code unit 索引，一个 emoji / 扩展汉字占
 * 两个 Char；宽度按两个 code unit 分别询问度量后累加（等价「按两字计」），本层不做
 * 字形簇合并，也不预判附加符号是否占宽。
 *
 * 〔纯度〕纯函数：不读时钟、不抛运行时异常、不就地改动入参；同一度量与文本两次调用
 * 结果一致。
 */
class TextMeasure(private val metrics: CharMetrics) {

    /**
     * 逐字累加文本宽度（px）。
     *
     * 空串返回 0；代理对两个 code unit 各计一次；字符宽度为负属度量实现脏数据，本层
     * 不二次钳制，避免把度量错误静默洗成合法值。
     */
    fun widthOf(text: String): Float {
        var total = 0f
        for (ch in text) {
            total += metrics.widthOf(ch)
        }
        return total
    }

    /**
     * 文本宽度是否不超过 [maxWidth]。
     *
     * 相等视为放得下（含边界）；[maxWidth] ≤ 0 时仅空串能放下。判定只比较累加宽度，
     * 不在本方法内做断行。
     */
    fun fitsIn(text: String, maxWidth: Float): Boolean = widthOf(text) <= maxWidth
}
