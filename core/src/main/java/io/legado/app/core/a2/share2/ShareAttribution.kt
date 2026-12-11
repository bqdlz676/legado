package io.legado.app.core.a2.share2

/**
 * 署名与出处行拼装工具；纯函数，不持有状态。
 *
 * 为什么空字段跳过而不是留空槽：分享出处行出现连续分隔符或空括号会显得半成品；
 * 只拼非空字段，分隔符数量随实有字段收敛。
 */
object ShareAttribution {

    /** 字段间分隔符。 */
    private const val SEPARATOR = " · "

    /**
     * 拼装出处行：书名 / 篇名、作者、来源依次拼接，空字段跳过。
     * 全部为空返回空串，不造空分隔行。
     */
    fun assemble(title: String, author: String, source: String): String {
        val parts = listOf(title.trim(), author.trim(), source.trim()).filter { it.isNotEmpty() }
        return parts.joinToString(SEPARATOR)
    }

    /**
     * 带链接的出处行：链接作为末位字段；链接为空时不占位。
     */
    fun assembleWithUrl(title: String, author: String, source: String, url: String): String {
        val base = assemble(title, author, source)
        val link = url.trim()
        if (link.isEmpty()) return base
        return if (base.isEmpty()) link else "$base$SEPARATOR$link"
    }

    /** 非空字段列表；供上层按需排版，不做分隔符拼装。 */
    fun parts(title: String, author: String, source: String): List<String> =
        listOf(title.trim(), author.trim(), source.trim()).filter { it.isNotEmpty() }

    /** 是否为可识别链接（http/https 开头）；其余文本不按链接占位。 */
    fun isUrl(text: String): Boolean {
        val normalized = text.trim()
        return normalized.startsWith("http://") || normalized.startsWith("https://")
    }

    /** 篇章式出处行：篇名在前、作者在后，缺项顺延；与书目式仅字段顺序不同。 */
    fun articleLine(title: String, author: String, source: String): String =
        listOf(title.trim(), author.trim(), source.trim()).filter { it.isNotEmpty() }.joinToString(SEPARATOR)

    /** 书名号包裹篇名的出处行；篇名为空时不造空书名号。 */
    fun bracketedTitle(title: String, author: String, source: String): String {
        val parts = parts(title, author, source)
        val titled = if (title.trim().isEmpty()) parts else listOf("《${title.trim()}》") + parts.drop(1)
        return titled.joinToString(SEPARATOR)
    }

    /** 单字段归一：去首尾空白；空串保持空串，供拼装前清洗。 */
    fun normalizePart(raw: String): String = raw.trim()

    /** 字段非空判定；供上层过滤缺项，不暴露内部空白细节。 */
    fun isPresent(raw: String): Boolean = raw.trim().isNotEmpty()

    /** 仅书名 / 篇名单行；缺项返回空串。 */
    fun titleOnly(title: String): String = normalizePart(title)

    /** 链接协议判定：http / https / 未知；非链接返回 unknown。 */
    fun protocolOf(url: String): String {
        val normalized = normalizePart(url)
        return when {
            normalized.startsWith("https://") -> "https"
            normalized.startsWith("http://") -> "http"
            else -> "unknown"
        }
    }

    /** 是否任一字段非空；全空出处行不进入分享产物。 */
    fun hasAnyPart(title: String, author: String, source: String): Boolean =
        isPresent(title) || isPresent(author) || isPresent(source)

    /** 批量归一：多字段依次去空白，保持原顺序；供拼装前统一清洗。 */
    fun normalizeAll(vararg raw: String): List<String> = raw.map { normalizePart(it) }

    /** 字段分隔符对外只读暴露；上层自组出处行时与本件口径一致。 */
    fun separator(): String = SEPARATOR
}
