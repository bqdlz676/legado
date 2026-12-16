package io.legado.app.core.text.layout.rhythm

/**
 * 版面密度量：由全章计数与页数折算成「每页行数 / 每页注数 / 每页图数 / 每行字数」。
 *
 * 〔口径〕页数为 0（或负）时不做除法，[of] 返回 null，由上层按空章兜底；
 * 每行字数以总行数为除数，行数为 0 时记 0.0，同样不除零。负计数先钳 0，避免脏样本把密度顶成负档。
 * 密度只出无量纲比率，不含字号 / 行距像素；倍数由 [RhythmProfile] 给出。
 */
data class Density(
    val linesPerPage: Double,
    val notesPerPage: Double,
    val figuresPerPage: Double,
    val charsPerLine: Double,
) {

    companion object {

        /**
         * 由计数折算密度。
         *
         * @param lines 全章总行数。
         * @param notes 全章注数（脚注 / 夹注条目合计）。
         * @param figures 全章图版数。
         * @param chars 全章正文字符数（不含图注）。
         * @param pages 全章页数；≤ 0 返回 null。
         */
        fun of(lines: Int, notes: Int, figures: Int, chars: Int, pages: Int): Density? {
            if (pages <= 0) return null
            val safeLines = lines.coerceAtLeast(0)
            val safeNotes = notes.coerceAtLeast(0)
            val safeFigures = figures.coerceAtLeast(0)
            val safeChars = chars.coerceAtLeast(0)
            return Density(
                linesPerPage = safeLines.toDouble() / pages,
                notesPerPage = safeNotes.toDouble() / pages,
                figuresPerPage = safeFigures.toDouble() / pages,
                charsPerLine = if (safeLines > 0) safeChars.toDouble() / safeLines else 0.0,
            )
        }
    }
}
