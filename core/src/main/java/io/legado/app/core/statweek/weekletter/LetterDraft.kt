package io.legado.app.core.statweek.weekletter

/**
 * 周报一行的待拼装草稿（文本拼装输入）。
 *
 * 为什么标签与值分开传：同值合并要按 [valueText] 归组，再把多个 [label] 并列到一行；
 * 若先拼成整句，归组时还要二次拆句，容易把值里的冒号误当分隔符。
 *
 * @param label 行标签（如书名 / 栏目名）；空白由拼装层兜底为「未命名」
 * @param valueText 行值文本（如时长文案）；同值文本参与合并
 */
data class LetterDraft(
    val label: String,
    val valueText: String,
)
