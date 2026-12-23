package io.legado.app.core.notes.tag.model

/**
 * 解析结果：去重后的标签 + 被超长截断留痕的原始条目。
 *
 * @property tags 入收集的标签，按首见次序；同归并键只留第一件。
 * @property truncated 因超 [NoteTag.MAX_LENGTH] 被截断的原始词，保留原样供上层回看，
 * 不静默吞掉超长件。
 */
data class TagParseResult(
    val tags: List<NoteTag>,
    val truncated: List<String>,
) {

    /** 是否有任何标签被截断留痕。 */
    val hasTruncated: Boolean get() = truncated.isNotEmpty()
}

/**
 * 从一段逗号 / 顿号 / 分号 / 空格分隔的文本解析标签：去重、剔空、超长截断留痕。
 *
 * 〔分隔口径〕中英文逗号、顿号、分号与各类空白都算分隔符；连续分隔符不产出空标签。
 */
object TagParse {

    /** 当作分隔符的标点；空白另行按字符判定。 */
    private val separators = setOf(',', '，', '、', ';', '；')

    /**
     * 解析一段文本。
     *
     * @param text 原始标签文本；null 以外由调用方保证字符串入参。
     * @param maxLength 单标签上限字数；默认 [NoteTag.MAX_LENGTH]。
     */
    fun parse(text: String, maxLength: Int = NoteTag.MAX_LENGTH): TagParseResult {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()

        for (ch in text) {
            if (separators.contains(ch) || Character.isWhitespace(ch)) {
                flush(current, tokens)
            } else {
                current.append(ch)
            }
        }
        flush(current, tokens)

        val tags = mutableListOf<NoteTag>()
        val truncated = mutableListOf<String>()
        tokens.forEach { token ->
            val raw = token.trim()
            if (raw.isEmpty()) return@forEach

            val kept = if (raw.length > maxLength) {
                truncated.add(raw)
                raw.take(maxLength)
            } else {
                raw
            }

            val tag = NoteTag.of(kept)
            if (tag.mergeKey.isNotEmpty() && tags.none { it.sameAs(tag) }) {
                tags.add(tag)
            }
        }
        return TagParseResult(tags = tags.toList(), truncated = truncated.toList())
    }

    /** 把暂存字符落成一个词；暂存为空时不补空串。 */
    private fun flush(buf: StringBuilder, out: MutableList<String>) {
        if (buf.isNotEmpty()) {
            out.add(buf.toString())
            buf.clear()
        }
    }
}
