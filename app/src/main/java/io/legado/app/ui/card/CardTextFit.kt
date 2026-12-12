package io.legado.app.ui.card

/**
 * 卡片文本截断的唯一实现（纯 JVM，无 Compose / Android 依赖）。
 *
 * 为什么要有这一处：卡面有六处超长文本截断（书脊书名、类名、朝代、书摘、专题竖排、马克思竖排槽位），
 * 原先各自写 `text.take(n) + "…"`。`String.take` 数的是 **Char**，而 emoji 与 CJK 扩展 B 区（如 U+20BB7 𠮷）
 * 在 UTF-16 里占两个 Char（代理对）。按 Char 截断会把代理对劈成两半，屏幕上就是一个「�」——
 * 真机上表现为「书名里那个 emoji 变成了方块」，且只在恰好截在那个字时才出现，测不出来、看代码也看不出来。
 *
 * 口径选择：按 **CodePoint** 截断（一个视觉字 = 一个码点），代价是 emoji 与扩展汉字各占一格。
 * 为什么不用字素簇（grapheme cluster）：`BreakIterator` 会引入 locale 状态且每次调用都分配，
 * 在卡面列表滚动时是笔实打实的开销；而卡片场景只用「中文 + 少量 emoji」，码点粒度足够且零额外依赖。
 * 适用：所有卡面竖排 / 单行封顶；不适用于需要精确字形断行的正文排版（那是阅读页的事）。
 */
object CardTextFit {

    /** 省略号用中文单字省略号：与卡面其余文案同一排印口径，不用三个半角点。 */
    const val ELLIPSIS: String = "…"

    /**
     * 只保留前 [keep] 个码点，不加省略号。
     *
     * 为什么单独提供一个「不加省略号」的版本：书脊 / 类名 / 朝代三处原逻辑是 `take(n) + "…"`，
     * 即「保留 n 格再补省略号」，总格数为 n+1。若统一走 [ellipsize] 会少显示一个字，
     * 属于为修 bug 顺手改了观感——不允许。
     */
    fun clip(text: String, keep: Int): String {
        if (keep <= 0) return ""
        val count = text.codePointCount(0, text.length)
        if (count <= keep) return text
        return text.substring(0, text.offsetByCodePoints(0, keep))
    }

    /**
     * 整段最多 [limit] 个码点，超出时以省略号占最后一格（总格数恒等于 [limit]）。
     *
     * 为什么单独给这个语义：书摘分享卡是「6 列 × 12 字」的固定画布，容量是硬上限，
     * 省略号必须占掉一格，否则最后一行会多挤出一列，把画布拉歪。
     */
    fun ellipsize(text: String, limit: Int): String {
        if (limit <= 0) return ""
        val count = text.codePointCount(0, text.length)
        if (count <= limit) return text
        if (limit == 1) return ELLIPSIS
        return clip(text, limit - 1) + ELLIPSIS
    }

    /** 码点长度：判断「是否超长」必须与截断口径同源，否则出现「判定说不长、截断却动了」的错位。 */
    fun length(text: String): Int = text.codePointCount(0, text.length)

    /** 是否超出 [limit] 个码点；判定与截断同源，避免 Char / CodePoint 两套尺子。 */
    fun exceeds(text: String, limit: Int): Boolean = length(text) > limit

    /**
     * 忽略大小写找命中区间，返回的是**原文**里的 Char 偏移（`end` 为开区间）。
     *
     * 为什么不用 `text.lowercase().indexOf(key.lowercase())`：`lowercase()` 不保证长度不变
     * （「İ」小写后是两个字符、德语「ß」大写是「SS」），一旦长度变了，用小写串里的下标去切原文
     * 就会出现两种后果：切错位置，或者 `end` 越过原文长度直接抛 `StringIndexOutOfBoundsException` ——
     * 后者是在 composition 里炸的，等于列表滚到某一条搜索命中就崩。
     *
     * 做法：逐码点比较（`Character.toLowerCase` 后比较），命中则用原文的 Char 偏移返回。
     * 码点对齐保证切点永远落在完整字符上，emoji / 扩展汉字不会被劈成「�」。
     *
     * @return 命中区间（含 start、不含 end）；未命中或 key 为空返回 null。
     */
    fun findIgnoreCase(text: String, key: String): IntRange? {
        if (key.isEmpty() || text.isEmpty()) return null
        val keyCps = key.codePoints().toArray()
        val limit = text.codePointCount(0, text.length) - keyCps.size
        if (limit < 0) return null
        for (i in 0..limit) {
            val startCp = if (i == 0) 0 else text.offsetByCodePoints(0, i)
            if (matchesAt(text, startCp, keyCps)) {
                val endCp = text.offsetByCodePoints(startCp, keyCps.size)
                return startCp until endCp
            }
        }
        return null
    }

    /** 从原文 [startChar] 开始逐码点比较（忽略大小写）；命中返回 true。 */
    private fun matchesAt(text: String, startChar: Int, keyCps: IntArray): Boolean {
        var p = startChar
        for (k in keyCps) {
            if (p >= text.length) return false
            val cp = text.codePointAt(p)
            if (Character.toLowerCase(cp) != Character.toLowerCase(k)) return false
            p += Character.charCount(cp)
        }
        return true
    }

    /**
     * 把文本拆成「一个字一个 String」，供竖排逐字渲染。
     *
     * 为什么不能直接 `text.forEach { ch -> BasicText(ch.toString()) }`：那是按 Char 拆，
     * 代理对（emoji / CJK 扩展 B）会被劈成两个孤立代理，各自渲染就是两个「�」。
     * 截断按码点、渲染也按码点，两处必须同一把尺子，否则修了截断仍然出方块。
     */
    fun units(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<String>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(String(Character.toChars(cp)))
            i += Character.charCount(cp)
        }
        return out
    }
}
