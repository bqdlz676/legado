package io.legado.app.core.text.layout.hyphen

/**
 * 连字符插入：在合法断点处把连字符写进词形。
 *
 * 〔还原口径〕插入结果必须能按断点把 mark 摘回，逐字还原原词：
 * `result.substring(0, cut) + result.substring(cut + mark.length) == word`。
 * 本件不做断点合法性裁决，准入归 [Rule]。
 */
object Insert {

    /** 插入结果：[OK] 已插入；[INVALID] 断点越界 / mark 为空，原词不动；[DUP_MARK] 邻接已有连字符，就地合并不叠写。 */
    enum class Result { OK, INVALID, DUP_MARK }

    /** 插入结果载体：[word] 为插入后的词形（未插入时为原词）。 */
    data class Outcome(val word: String, val status: Result)

    /** 默认硬连字符。 */
    const val DEFAULT_MARK: String = "-"

    /** 软连字符（U+00AD）：排版层不可见，仅在真实折行处显示；由上层按需注入。 */
    const val SOFT_HYPHEN: String = "\u00AD"

    /**
     * 在 [cut] 处插入 [mark]。
     *
     * cut ≤0 或 ≥词长判 [Result.INVALID] 返原词；邻接已有 mark 判 [Result.DUP_MARK]，
     * 就地合并（不产生两个连续连字符），原词形保留。
     */
    fun insert(word: String, cut: Int, mark: String = DEFAULT_MARK): Outcome {
        if (cut <= 0 || cut >= word.length || mark.isEmpty()) return Outcome(word, Result.INVALID)
        val left = word.substring(0, cut)
        val right = word.substring(cut)
        if (left.endsWith(mark) || right.startsWith(mark)) return Outcome(word, Result.DUP_MARK)
        return Outcome(left + mark + right, Result.OK)
    }
}
