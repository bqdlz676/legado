package io.legado.app.core.a2.audio2

/**
 * 朗读分段（纯 JVM 内核，零平台依赖）。
 * 为什么分段与时长分件：分段回答「一句话切成几段」，时长估算回答「每段念多久」；
 * 断句是文本结构问题，时长是语速换算问题，混在一件里会让统计口径互相串账。
 */
object Segment {

    /** 单段字数上限默认值：超过它的小句不再与相邻句合并。 */
    const val DEFAULT_MAX_CHARS: Int = 40

    /** 句读硬分隔：遇它必断句；换行一并归入。 */
    private val SENTENCE_DELIMITERS = setOf('。', '！', '？', '!', '?', '；', ';', '\n')

    /**
     * 分段回执中的单段（不可变纯数据）。
     * @param text 段文本；不含段间分隔符之外的附加标记。
     * @param index 段序，从 0 起。
     * @param resplit 单句超上限、按字数二次硬切产生；true 时该段不是自然句读边界。
     */
    data class Segment(
        val text: String,
        val index: Int,
        val resplit: Boolean,
    )

    /**
     * 分段结果（不可变纯数据）。
     * @param segments 切出的段；空输入为空表。
     * @param emptyInput 文本为空白；true 时 [segments] 必为空表。
     */
    data class Segmentation(
        val segments: List<Segment>,
        val emptyInput: Boolean,
    )

    /**
     * 收口分段。
     * @param text 待朗读文本；空白判 [Segmentation.emptyInput]。
     * @param maxChars 单段字数上限；≤0 回落 [DEFAULT_MAX_CHARS]。
     */
    fun split(text: String, maxChars: Int = DEFAULT_MAX_CHARS): Segmentation {
        if (text.isBlank()) {
            return Segmentation(segments = emptyList(), emptyInput = true)
        }

        val safeMax = if (maxChars <= 0) DEFAULT_MAX_CHARS else maxChars
        val clauses = splitByClause(text)
        val segments = ArrayList<Segment>()
        var index = 0
        var buffer = StringBuilder()

        fun flushBuffer() {
            if (buffer.isNotEmpty()) {
                segments.add(Segment(buffer.toString(), index++, resplit = false))
                buffer = StringBuilder()
            }
        }

        for (clause in clauses) {
            // 已攒内容再加本句会超上限：先封段，再看本句自身是否超长。
            if (buffer.isNotEmpty() && buffer.length + clause.length > safeMax) {
                flushBuffer()
            }
            if (clause.length <= safeMax) {
                buffer.append(clause)
            } else {
                // 单句仍超上限：二次按字数硬切，各片标 resplit；末片不足上限也照切。
                flushBuffer()
                var rest = clause
                while (rest.length > safeMax) {
                    segments.add(Segment(rest.substring(0, safeMax), index++, resplit = true))
                    rest = rest.substring(safeMax)
                }
                if (rest.isNotEmpty()) {
                    segments.add(Segment(rest, index++, resplit = true))
                }
            }
        }
        flushBuffer()

        return Segmentation(segments = segments, emptyInput = false)
    }

    /** 按句读硬分隔切成小句；分隔符留在前一小句尾，不另起空段。 */
    private fun splitByClause(text: String): List<String> {
        val clauses = ArrayList<String>()
        val buffer = StringBuilder()
        for (ch in text) {
            buffer.append(ch)
            if (ch in SENTENCE_DELIMITERS) {
                clauses.add(buffer.toString())
                buffer.clear()
            }
        }
        if (buffer.isNotEmpty()) clauses.add(buffer.toString())
        return clauses
    }
}
