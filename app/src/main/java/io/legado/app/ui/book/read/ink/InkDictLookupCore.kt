package io.legado.app.ui.book.read.ink

/**
 * 选词词典纯裁决（对账 D02）。
 *
 * 词典查询本体复用外部 `DictDialog`（D 类范围外模块）；本件只做取词归一与合法性裁决：
 * 空白 / 纯标点落选，首尾标点剥离，超长选词截断到词条上限。不内置任何词典数据。
 */
object InkDictLookupCore {

    /** 词条长度上限：超出按首段截断，避免整段正文喂入词典。 */
    const val MAX_WORD_LENGTH = 40

    /** 首尾需要剥离的标点（中英文常见括号 / 引号 / 逗号句号顿号等）。 */
    private val STRIP_PUNCT = setOf(
        ' ', '　', '"', '“', '”', '\'', '‘', '’', '《', '》', '〈', '〉',
        '(', ')', '（', '）', '[', ']', '【', '】', '「', '」', '、', '，', '。', '；',
        '：', '？', '！', ',', '.', ';', ':', '?', '!', '…', '—',
    )

    /**
     * 归一取词：null / 空白 / 纯标点 → null；否则去首尾空白与标点，超长截断。
     * 短语（含空格的多字选择）整体保留，不在本件分词。
     */
    fun normalize(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        var start = 0
        var end = text.length
        while (start < end && text[start] in STRIP_PUNCT) start++
        while (end > start && text[end - 1] in STRIP_PUNCT) end--
        val word = text.substring(start, end).trim()
        if (word.isEmpty() || word.all { it in STRIP_PUNCT }) return null
        return if (word.length > MAX_WORD_LENGTH) word.take(MAX_WORD_LENGTH) else word
    }

    /** 词典入口是否可用：归一后非空即可用。 */
    fun isLookupable(raw: String?): Boolean = normalize(raw) != null
}
