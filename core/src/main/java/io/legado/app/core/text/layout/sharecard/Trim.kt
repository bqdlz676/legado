package io.legado.app.core.text.layout.sharecard

/**
 * 摘录截断档位（三档留痕 + 未截断）。
 *
 * 断句优先级：句末标点（。！？；）→ 逗号（，）→ 硬截加省略号。分享卡断在半句最难看，
 * 能落在句末就不落逗号；全无停顿点才硬截，不把残句当完整句送出去。
 */
enum class TrimMode {

    /** 未截断：原文行数未超上限，原样保留。 */
    WHOLE,

    /** 截在句末标点：保留到最近一个句末标点（含标点本体）。 */
    SENTENCE_CUT,

    /** 无句末标点，退而截在最近逗号（含逗号本体）。 */
    COMMA_CUT,

    /** 句末 / 逗号都没有：按上限硬截，末尾补省略号。 */
    HARD_CUT,
}

/**
 * 截断结果快照（不可变）。
 *
 * @param lines 截断后保留的折行；[text] 为各行拼回的摘录正文，供上层回写 / 落版。
 * @param mode 截断档位，见 [TrimMode]。
 * @param truncated true 表示发生过截断（[TrimMode.WHOLE] 为 false）。
 */
data class TrimResult(
    val lines: List<String>,
    val text: String,
    val mode: TrimMode,
    val truncated: Boolean,
)

/**
 * 摘录行数截断纯算法：输入 [Line] 折出的行表，超 [maxLines] 时按句 → 逗号 → 硬截三档回退。
 *
 * 为什么按行表而非原文截断：折行容量已由 [Line] 依版心宽算定，截断只决定「留几行、最后一行
 * 落在哪一个停顿点」，不再二次折行；停顿点在某一行内时，该行截到标点之后，其前各行原样保留。
 */
object Trim {

    /** 句末停顿标点：第一优先落点。 */
    private val SENTENCE_END_CHARS: Set<Char> = setOf('。', '！', '？', '；')

    /** 句中逗号：第二优先落点。 */
    private val COMMA_CHARS: Set<Char> = setOf('，')

    /** 硬截收尾省略号：单字省略号，避免与原文句读标点混淆。 */
    private const val ELLIPSIS: String = "…"

    /**
     * 截断入口。
     *
     * @param text 已折行的摘录各行；空表直接记 [TrimMode.WHOLE]。
     * @param maxLines 摘录行数上限；<1 视为口径非法，防御性不截断、原样返回。
     */
    fun trim(text: List<String>, maxLines: Int): TrimResult {
        if (text.isEmpty() || maxLines < 1 || text.size <= maxLines) {
            return TrimResult(text, text.joinToString(""), TrimMode.WHOLE, truncated = false)
        }

        val kept = text.take(maxLines)

        val sentenceHit = lastPause(kept, SENTENCE_END_CHARS)
        if (sentenceHit != null) {
            val (lineIndex, charIndex) = sentenceHit
            val lines = cutAt(kept, lineIndex, charIndex)
            return TrimResult(lines, lines.joinToString(""), TrimMode.SENTENCE_CUT, truncated = true)
        }

        val commaHit = lastPause(kept, COMMA_CHARS)
        if (commaHit != null) {
            val (lineIndex, charIndex) = commaHit
            val lines = cutAt(kept, lineIndex, charIndex)
            return TrimResult(lines, lines.joinToString(""), TrimMode.COMMA_CUT, truncated = true)
        }

        // 全无停顿点：硬截到上限行，末行补省略号，明示这是残段而非完句。
        val lines = kept.dropLast(1) + (kept.last() + ELLIPSIS)
        return TrimResult(lines, lines.joinToString(""), TrimMode.HARD_CUT, truncated = true)
    }

    /** 从末行向前找最近一个停顿标点；返回（行序 0 起, 字符序 0 起），找不到返回 null。 */
    private fun lastPause(lines: List<String>, chars: Set<Char>): Pair<Int, Int>? {
        for (lineIndex in lines.indices.reversed()) {
            val charIndex = lastIndexOfAny(lines[lineIndex], chars)
            if (charIndex >= 0) return lineIndex to charIndex
        }
        return null
    }

    /** 截到命中行的停顿点：之前各行原样，命中行只留到标点之后；截空的行丢弃。 */
    private fun cutAt(lines: List<String>, lineIndex: Int, charIndex: Int): List<String> {
        val head = lines.subList(0, lineIndex).toMutableList()
        val tail = lines[lineIndex].substring(0, charIndex + 1)
        if (tail.isNotEmpty()) head += tail
        return head
    }

    /** 字符集最后命中位置扫描；不依赖 stdlib 的 Collection 重载，口径显式。 */
    private fun lastIndexOfAny(text: String, chars: Set<Char>): Int {
        for (index in text.indices.reversed()) {
            if (text[index] in chars) return index
        }
        return -1
    }
}
