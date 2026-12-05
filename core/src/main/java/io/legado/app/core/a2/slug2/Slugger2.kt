package io.legado.app.core.a2.slug2

/**
 * 标识化内核（纯计算）。
 *
 * 职责边界：只吃 `String` / `List<String>`，不读文件、不接 IO、不持线程；
 * 大小写折叠 → 去标点与空白 → 白名单保留 → 分隔符归并 → 空结果兜底 → 超长钳制，
 * 全部为纯函数。外部落库 / 路由 / 文件名拼接归上层，本件只给标识回执。
 *
 * 与既有 `a2/align2`、`a2/width2`、`core/util` 同域邻近实现互不 import，口径独立。
 */
object Slugger2 {

    /** 默认分隔符：短横线。 */
    const val DEFAULT_SEPARATOR: Char = '-'

    /** 默认兜底词：清洗后无任何可留字符时启用。 */
    const val DEFAULT_FALLBACK: String = "item"

    /** 默认白名单：连字符、下划线、点号在清洗中原样保留。 */
    val DEFAULT_WHITELIST: Set<Char> = setOf('-', '_', '.')

    /**
     * 标识化主入口。
     *
     * @param raw 原始文本
     * @param separator 非法字符降级用的分隔符；空白 / 字母数字 / 控制符判 INVALID
     * @param whitelist 除字母数字外原样保留的字符集
     * @param case 大小写折叠口径
     * @param fallback 空结果兜底词；兜底词同样过一遍清洗
     * @param maxLen 标识最大长度；`Int.MAX_VALUE` 表示不钳制
     */
    fun slugify(
        raw: String,
        separator: Char = DEFAULT_SEPARATOR,
        whitelist: Set<Char> = DEFAULT_WHITELIST,
        case: SlugCase2 = SlugCase2.FOLD,
        fallback: String = DEFAULT_FALLBACK,
        maxLen: Int = Int.MAX_VALUE,
    ): SlugResult2 {
        if (separator.isWhitespace() || separator.isLetterOrDigit() || separator.isISOControl()) {
            return SlugResult2(raw, "", SlugMark2.INVALID, 0, false, 0)
        }

        val folded = when (case) {
            SlugCase2.KEEP -> raw
            SlugCase2.UPPER -> raw.uppercase()
            SlugCase2.FOLD, SlugCase2.LOWER -> raw.lowercase()
        }

        val cleaned = cleanToken(folded, separator, whitelist)
        var removed = removedCount(folded, separator, whitelist)

        var slug = cleaned
        var fallbackUsed = false
        var mark = SlugMark2.PLAIN

        if (slug.isEmpty()) {
            fallbackUsed = true
            val cleanFallback = cleanToken(fallback, separator, whitelist)
            if (cleanFallback.isEmpty()) {
                return SlugResult2(raw, "", SlugMark2.INVALID, removed, true, 0)
            }
            slug = cleanFallback
            mark = SlugMark2.ASSUMED
        }

        if (maxLen >= 0 && slug.length > maxLen) {
            slug = slug.substring(0, maxLen).trimEnd(separator)
            if (slug.isEmpty()) {
                slug = cleanToken(fallback, separator, whitelist)
                fallbackUsed = true
                mark = if (slug.isEmpty()) SlugMark2.INVALID else SlugMark2.ASSUMED
            } else {
                mark = SlugMark2.CLAMPED
            }
        }

        return SlugResult2(raw, slug, mark, removed, fallbackUsed, sequence = 0)
    }

    /**
     * 重名消解：原名未撞集内标识直出；撞名则依次追加 `-1`、`-2`……直到空闲。
     *
     * @param base 已清洗的基础标识
     * @param seen 已占用标识集
     * @param start 起始序号
     */
    fun unique(
        base: String,
        seen: Set<String>,
        start: Int = 1,
        separator: Char = DEFAULT_SEPARATOR,
    ): UniqueSlug2 {
        if (base.isEmpty()) return UniqueSlug2("", 0, SlugMark2.INVALID)
        if (base !in seen) return UniqueSlug2(base, 0, SlugMark2.PLAIN)
        var seq = start
        while (true) {
            val candidate = "$base$separator$seq"
            if (candidate !in seen) return UniqueSlug2(candidate, seq, SlugMark2.ASSUMED)
            seq++
        }
    }

    /**
     * 批量标识化：内部维护已占用集，逐条清洗后做重名消解，顺序保持与入参一致。
     */
    fun slugifyAll(
        inputs: List<String>,
        separator: Char = DEFAULT_SEPARATOR,
        whitelist: Set<Char> = DEFAULT_WHITELIST,
        case: SlugCase2 = SlugCase2.FOLD,
        fallback: String = DEFAULT_FALLBACK,
        maxLen: Int = Int.MAX_VALUE,
    ): List<SlugResult2> {
        val seen = HashSet<String>()
        return inputs.map { raw ->
            val base = slugify(raw, separator, whitelist, case, fallback, maxLen)
            if (base.mark == SlugMark2.INVALID) return@map base
            val u = unique(base.slug, seen, separator = separator)
            seen.add(u.slug)
            base.copy(
                slug = u.slug,
                sequence = u.sequence,
                mark = if (u.sequence > 0) SlugMark2.ASSUMED else base.mark,
            )
        }
    }

    /** 清洗单个标识：留字母数字与白名单，其余降级为单分隔符，首尾分隔符裁掉。 */
    private fun cleanToken(text: String, separator: Char, whitelist: Set<Char>): String {
        val sb = StringBuilder()
        var lastSep = false
        var started = false
        for (ch in text) {
            val keep = ch.isLetterOrDigit() || whitelist.contains(ch)
            if (keep) {
                sb.append(ch)
                started = true
                lastSep = false
            } else if (!lastSep && started) {
                sb.append(separator)
                lastSep = true
            }
        }
        while (sb.isNotEmpty() && sb.first() == separator) sb.deleteCharAt(0)
        while (sb.isNotEmpty() && sb.last() == separator) sb.deleteCharAt(sb.length - 1)
        return sb.toString()
    }

    /** 统计未被原样保留的码点数（标点 / 空白 / 控制符等）。 */
    private fun removedCount(text: String, separator: Char, whitelist: Set<Char>): Int =
        text.count { !(it.isLetterOrDigit() || whitelist.contains(it)) }
}
