package io.legado.app.core.text.layout.reflow

/**
 * 切换后顶行对齐策略：锚行在新版式页内怎么摆。
 *
 * 两种策略各自给落点与选择依据：
 * - [TOP_ALIGN]：把锚所在行顶到新页第 0 行。选择依据：重排后读者重新起读，
 *   页首留白最大化、行起点固定；字号/横竖排剧变时避免锚行贴着页底。
 * - [KEEP_RELATIVE_LINE]：沿用旧版式锚行在页内的相对行序号，视觉位置连续。
 *   选择依据：轻微微调（行距、边距）时读者视线不跳动；旧行号超新页容量时钳到末行。
 */
enum class TopLinePolicy(val rationale: String) {

    /** 锚行顶页首。 */
    TOP_ALIGN("重排后重新对齐页首：锚行固定到页第 0 行，页首留白最大化，适合字号/横竖排剧变。"),

    /** 保持与页首的相对行位置。 */
    KEEP_RELATIVE_LINE("保持页内相对行位置：沿用旧行序号，视线连续；容量不足时钳到末行，适合行距边距微调。");

    /** 按策略调整落点的页内行号；页序不动，只改行位置。 */
    fun apply(locator: Locator, oldLocator: Locator, layout: ReflowLayoutModel): Locator {
        val lastLine = layout.linesPerPage().coerceAtLeast(1) - 1
        val lineInPage = when (this) {
            TOP_ALIGN -> 0
            KEEP_RELATIVE_LINE -> oldLocator.lineInPage.coerceIn(0, lastLine)
        }
        return locator.copy(lineInPage = lineInPage)
    }
}
