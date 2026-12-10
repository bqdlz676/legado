package io.legado.app.core.a2.share2

/**
 * 分享产物标记三态：供上层按档统计消费，本层不据此改判截取结论。
 *
 * 为什么本地各包自带一份枚举：包间约定互不 import，不能跨包共用标记件；
 * 三态口径与同族裁决件一致，命名对齐便于上层统一聚合。
 */
enum class EntryTag {
    /** 文案原样截取，未触发截断或收口。 */
    ASSUMED,

    /** 超长被截到长度上限并补省略号。 */
    CLAMPED,

    /** 输入非法（空文案、非正长度上限），结果收口到空串并留痕。 */
    INVALID,
}

/**
 * 文段截取与排版工具；纯函数，不持有状态。
 *
 * 为什么截取与换行收在一件：分享产物的正文长度约束与折行规则必须同口径，
 * 散在两处会出现「截到上限却折行超宽」的不一致。
 */
object ShareText {

    /** 省略号；超长截断时补在截取段末尾。 */
    private const val ELLIPSIS = "…"

    /**
     * 截取到 [maxChars] 字符；超长截掉尾部并补省略号。
     * 上限 ≤0 返回空串；空文案返回空串。
     */
    fun excerpt(text: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length <= maxChars) return trimmed
        val cut = if (maxChars <= ELLIPSIS.length) {
            ""
        } else {
            trimmed.substring(0, maxChars - ELLIPSIS.length)
        }
        return cut + ELLIPSIS
    }

    /**
     * 按 [maxWidth] 折行；优先在空白处断开，放不下整词时按字符兜底断行。
     * 宽度 ≤0 返回空列表；空文案返回空列表。
     */
    fun wrapLines(text: String, maxWidth: Int): List<String> {
        if (maxWidth <= 0) return emptyList()
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val words = trimmed.split(WHITESPACE_RUN)
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (candidate.length <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines += current
                    current = ""
                }
                val chunks = chunkWord(word, maxWidth)
                current = chunks.first()
                lines += chunks.drop(1)
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines
    }

    /** 多段正文拼接：段间空一行，空段跳过。 */
    fun joinParagraphs(paragraphs: List<String>): String =
        paragraphs.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")

    /** 单词超宽时按字符硬断成等宽块；首块进当前行，其余块各占一行。 */
    private fun chunkWord(word: String, maxWidth: Int): List<String> {
        if (word.length <= maxWidth) return listOf(word)
        val chunks = mutableListOf<String>()
        var from = 0
        while (from < word.length) {
            val to = (from + maxWidth).coerceAtMost(word.length)
            chunks += word.substring(from, to)
            from = to
        }
        return chunks
    }

    private val WHITESPACE_RUN = Regex("\\s+")
}
