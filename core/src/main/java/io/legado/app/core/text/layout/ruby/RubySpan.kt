package io.legado.app.core.text.layout.ruby

/**
 * 一个注音块：半开 `[baseStart, baseEnd)` 字序号区间 + 注音串（反切 / 拼音 / 假名）。
 *
 * 〔区间口径〕含首不含尾，与排版字位半开区间一致；空区间（end ≤ start）或空注音串不产生
 * 落位，由 fit 与 place 两层共同兜住，不静默丢条目——无效块在统计里记 invalid 留痕。
 *
 * @property baseStart 首字正文字位序（含）。
 * @property baseEnd 尾字之后的正文字位序（不含）。
 * @property rubyText 注音串：反切如「苦切」、拼音如「shū」、假名为读假名；原样不改写。
 */
data class RubySpan(
    val baseStart: Int,
    val baseEnd: Int,
    val rubyText: String,
) {

    /** 覆盖正文字数；空区间记 0，供宽度对账与统计使用。 */
    val baseLength: Int get() = (baseEnd - baseStart).coerceAtLeast(0)

    /** 无效块：区间倒挂（end ≤ start）或注音串为空（含纯空白）。 */
    val invalid: Boolean get() = baseEnd <= baseStart || rubyText.isBlank()
}
