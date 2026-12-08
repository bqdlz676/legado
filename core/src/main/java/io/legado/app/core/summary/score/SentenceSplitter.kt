package io.legado.app.core.summary.score

/**
 * 纯 JVM 切句器：只依赖字符扫描，不引入分词库与外部 IO。
 */
object SentenceSplitter {

    // 切句边界标点：句号、感叹号、问号、分号与换行；半角等价符号不在规格内，保持全集最小化
    private val DELIMITERS = charArrayOf('。', '！', '？', '；', '\n')

    /**
     * 按标点与换行切分文本，标点保留在句子末尾；纯空白片段跳过且不占序号。
     * 输入空串直接回空表，保证上层链路对空数据不抛异常。
     */
    fun split(text: String): List<Sentence> {
        if (text.isEmpty()) return emptyList()

        val result = mutableListOf<Sentence>()
        var builder = StringBuilder()
        var segStart = 0
        var index = 0

        fun flush(endExclusive: Int) {
            val raw = builder.toString()
            // 纯空白句（含仅由空格构成的片段）不成语义单元，跳过；跳过不占 index，保证保留句序号连续
            if (raw.isNotBlank()) {
                result.add(Sentence(index, raw, segStart, endExclusive))
                index++
            }
            builder = StringBuilder()
        }

        for (i in text.indices) {
            val c = text[i]
            if (builder.isEmpty()) segStart = i
            builder.append(c)
            if (c in DELIMITERS) flush(i + 1)
        }
        // 末尾无标点的残句也要保留，避免正文被截断在最后一个标点处
        if (builder.isNotEmpty()) flush(text.length)
        return result
    }
}
