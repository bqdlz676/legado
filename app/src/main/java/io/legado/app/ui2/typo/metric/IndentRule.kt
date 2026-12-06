package io.legado.app.ui2.typo.metric

/**
 * 段落首行缩进规则（em 口径，返回值与 [base] 同量纲）。
 *
 *  - 空串 / 纯空白：不缩进，返回 0；
 *  - 对话行（以引号 / 括号起首）：缩进归零，对话顶格；
 *  - 标题行（短行且无句读收尾标点）：不缩进；
 *  - 其余正文段落：返回 [base]（正文一般为两字符缩进）。
 *
 * 纯函数，不依赖 Compose，可单测。
 */
fun firstLineIndent(text: String, base: Float): Float {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0f

    val first = trimmed.first()
    if (DIALOGUE_OPENERS.contains(first)) return 0f

    if (looksLikeTitle(trimmed)) return 0f

    return base
}

/** 标题判定：短行，且不含句读收尾标点（诗题、回目、小标题均属此类）。 */
private fun looksLikeTitle(line: String): Boolean {
    if (line.length > TITLE_MAX_CHARS) return false
    return line.none { it in SENTENCE_TERMINALS }
}

private const val TITLE_MAX_CHARS = 18

/** 对话起首符号：引号、单引号、直角引号、括号。 */
private val DIALOGUE_OPENERS = setOf(
    '“', '‘', '「', '『', '（', '"', '\'', '(',
)

/** 句读收尾标点：出现即视为正文句，不再按标题顶格处理。 */
private val SENTENCE_TERMINALS = setOf(
    '。', '！', '？', '；', '…', '，', '、', '.', '!', '?', ';', ',',
)
