package io.legado.app.core.reading.gauge.mark

/**
 * 当前章高亮挑选：同章并列取距当前比值更近者；无命中回落章序最近章。
 *
 * 〔口径〕
 * - 标记表为空或全非法返 null，不抛异常。
 * - 同章命中可能并列（一章多界标）：取位置与当前比值差绝对值更小者；比值非有限按 0 计。
 * - 无同章命中：按章序差绝对值挑最近；章序差并列时取章序小者（靠左靠首）。
 */
object MarkPick {

    fun pick(currentChapter: Int, currentRatio: Double, marks: List<ChapterMark>): ChapterMark? {
        val valid = marks.filter { it.valid }
        if (valid.isEmpty()) return null

        val sameChapter = valid.filter { it.chapter == currentChapter }
        if (sameChapter.isNotEmpty()) {
            val ratio = if (currentRatio.isFinite()) currentRatio.coerceIn(0.0, 1.0) else 0.0
            return sameChapter.minByOrNull { Math.abs(it.position - ratio) }
        }

        return valid.minWithOrNull(
            compareBy({ Math.abs(it.chapter - currentChapter) }, { it.chapter }),
        )
    }
}
