package io.legado.app.core.typescale.rem

/**
 * 字号 → 首行缩进等比派生（纯计算）。
 *
 * 〔口径〕缩进 = 字号 × 缩进字数；汉字整字宽一字号。
 *  - 缩进字数钳在 [0, MAX_CHARS]：超过四字缩进会把段首推出半行，读者找不到起句。
 *  - 字数为 0 即顶格排版；字号非法返回 0。
 *  - 本层只算缩进量；"首行 / 整段"的适用范围由上层排版规则决定。
 */
object RemIndent {

    /** 默认缩进字数（中文散文两字起首）。 */
    const val DEFAULT_CHARS: Int = 2

    /** 缩进字数上限。 */
    const val MAX_CHARS: Int = 4

    /** 由字号派生首行缩进量；[chars] 越界自动夹取。 */
    fun derive(fontSize: Float, chars: Int = DEFAULT_CHARS): Float {
        if (fontSize <= 0f || fontSize.isNaN()) return 0f
        val safeChars = chars.coerceIn(0, MAX_CHARS)
        return fontSize * safeChars
    }

    /** 反推缩进对应的字数（按字号整字口径取整）；字号非法返回 0。 */
    fun charsOf(indent: Float, fontSize: Float): Int {
        if (fontSize <= 0f || fontSize.isNaN() || indent <= 0f) return 0
        return (indent / fontSize).toInt().coerceIn(0, MAX_CHARS)
    }
}
