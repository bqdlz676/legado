package io.legado.app.core.emptystate.text

/**
 * 文案净化：缺参回落、英文占位符剔除、长度上限夹取，全部纯字符串规则，可在 JVM 单测逐例核对。
 *
 * 为什么集中在此：长度口径（标题 24 / 说明 80 / 按钮 12）与回落口径若散到各页面，会出现同一态
 * 文案长短不一、占位符漏替换直接露给读者。规则收口后，构建期一次净化到位。
 */
object CopySanitizer {

    /** 标题长度上限（UTF-16 字符数）。 */
    const val TITLE_MAX: Int = 24

    /** 说明长度上限。 */
    const val DESCRIPTION_MAX: Int = 80

    /** 动作键长度上限。 */
    const val BUTTON_MAX: Int = 12

    /** 书名缺省回落：不再追问书名，用泛指承接。 */
    const val FALLBACK_BOOK: String = "此书"

    /** 关键词缺省回落。 */
    const val FALLBACK_QUERY: String = "相关内容"

    /** 年份缺省回落：年份本就为空，不补占位字。 */
    const val FALLBACK_YEAR: String = ""

    /** 遗留英文占位符：形如 {title} {book_name}，替换失败时整段剔除，不外露给读者。 */
    private val ENGLISH_PLACEHOLDER = Regex("\\{[A-Za-z_][A-Za-z0-9_]*}")

    /** 标题净化：夹到 [TITLE_MAX]。 */
    fun sanitizeTitle(raw: String): String = clamp(raw, TITLE_MAX)

    /** 说明净化：夹到 [DESCRIPTION_MAX]。 */
    fun sanitizeDescription(raw: String): String = clamp(raw, DESCRIPTION_MAX)

    /** 动作键净化：夹到 [BUTTON_MAX]。 */
    fun sanitizeButton(raw: String): String = clamp(raw, BUTTON_MAX)

    /**
     * 占位符填参：书名 / 关键词 / 年份为空或纯空白时走回落口径；填完再由 [clamp] 剔除遗留英文占位符。
     * 入参为 null 视同空串，不抛异常。
     */
    fun fill(template: String, bookName: String?, query: String?, year: String?): String {
        val book = bookName?.trim().orEmpty().ifBlank { FALLBACK_BOOK }
        val q = query?.trim().orEmpty().ifBlank { FALLBACK_QUERY }
        val y = year?.trim().orEmpty().ifBlank { FALLBACK_YEAR }
        return template
            .replace("{书名}", book)
            .replace("{关键词}", q)
            .replace("{年份}", y)
    }

    /**
     * 净化单段文案：去首尾空白 → 剔除遗留英文占位符 → 再修剪 → 超长截断到 [limit]。
     * 截断按字符数取前 [limit]，不补省略号，避免越限。
     */
    fun clamp(raw: String, limit: Int): String {
        val cleaned = ENGLISH_PLACEHOLDER.replace(raw.trim(), "").trim()
        return if (cleaned.length > limit) cleaned.substring(0, limit) else cleaned
    }
}
