package io.legado.app.core.a2.quotex2

/**
 * 摘录切分结果。
 *
 * @param parts 切出的摘录段，保序；整段引语内部不断开
 * @param resplit 存在句子本身超上限、被迫硬切的段
 * @param invalid 上限非正或原文空白，切分不可用
 */
data class ExcerptSplit(
    val parts: List<String>,
    val resplit: Boolean,
    val invalid: Boolean,
)

/**
 * 摘录切分器：按句读切句，单句超长再按字数硬切。
 *
 * 为什么先句读后硬切：按字数裸切会把引语与句读劈成两半，回源阅读时断句失真；
 * 引语括号内不参与断开，整段照录，保证被摘的原话完整。
 */
object Excerpt {

    /** 句读切分点：中英句号 / 分号 / 问号 / 叹号，切分点随前句保留。 */
    private const val SENTENCE_ENDS = "。；;！？!?"

    /** 引语开括号：括号内不参与句读断开。 */
    private val QUOTE_OPEN = setOf('「', '“', '『')

    /** 引语闭括号：与开括号成对收口。 */
    private val QUOTE_CLOSE = setOf('」', '”', '』')

    /**
     * 把原文切成不超 [maxChars] 的摘录段。
     *
     * @param text 待切原文
     * @param maxChars 单段字数上限；非正判 invalid
     */
    fun split(text: String, maxChars: Int): ExcerptSplit {
        val raw = text.trim()
        if (maxChars <= 0 || raw.isEmpty()) {
            return ExcerptSplit(emptyList(), resplit = false, invalid = true)
        }

        val parts = mutableListOf<String>()
        var resplit = false
        for (sentence in splitSentences(raw)) {
            if (sentence.isEmpty()) continue
            if (sentence.length <= maxChars) {
                parts.add(sentence)
            } else {
                // 单句本身超上限：句读兜底失效，只能按字数硬切并标 resplit，
                // 提示上层这段摘录本就超出卡片承载，需要二次摘选。
                resplit = true
                parts += hardCut(sentence, maxChars)
            }
        }
        return ExcerptSplit(parts, resplit = resplit, invalid = false)
    }

    /** 按句读切句；括号深度 > 0 时跳过断点，引语整段保留。 */
    private fun splitSentences(text: String): List<String> {
        val out = mutableListOf<String>()
        val buf = StringBuilder()
        var quoteDepth = 0
        for (c in text) {
            buf.append(c)
            when {
                c in QUOTE_OPEN -> quoteDepth++
                c in QUOTE_CLOSE -> {
                    quoteDepth = (quoteDepth - 1).coerceAtLeast(0)
                    if (quoteDepth == 0 && buf.toString().trim().isNotEmpty()) {
                        out.add(buf.toString().trim())
                        buf.clear()
                    }
                }
                c in SENTENCE_ENDS && quoteDepth == 0 -> {
                    out.add(buf.toString().trim())
                    buf.clear()
                }
            }
        }
        val tail = buf.toString().trim()
        if (tail.isNotEmpty()) out.add(tail)
        return out
    }

    /** 硬切兜底：按固定字数切段；超上限句子没有句读可依，只能这样保上限。 */
    private fun hardCut(sentence: String, maxChars: Int): List<String> {
        val out = mutableListOf<String>()
        var from = 0
        while (from < sentence.length) {
            val to = (from + maxChars).coerceAtMost(sentence.length)
            out.add(sentence.substring(from, to))
            from = to
        }
        return out
    }
}
