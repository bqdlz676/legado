package io.legado.app.core.a2.bidi

/**
 * 只读方向统计快照。
 *
 * 为什么做成不可变快照：统计件被排印层、埋点层随时读取；字段全只读，避免上层顺手改计数造成
 * 显示值与原始文本脱节。空文本归 [EMPTY]，各计数归零、平均段长为 0。
 */
data class BidiStats(
    val runCount: Int,
    val ltrChars: Int,
    val rtlChars: Int,
    val neutralChars: Int,
    val digitChars: Int,
    val punctChars: Int,
    val neutralRunCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val avgRunLength: Double,
) {

    companion object {
        /** 空文本基准：全部归零，供空态与兜底直接复用。 */
        val EMPTY = BidiStats(
            runCount = 0,
            ltrChars = 0,
            rtlChars = 0,
            neutralChars = 0,
            digitChars = 0,
            punctChars = 0,
            neutralRunCount = 0,
            assumedCount = 0,
            clampedCount = 0,
            avgRunLength = 0.0,
        )
    }
}

/**
 * 统计快照装配：口径全部回源 Run / Reorder / DirectionClassifier，不在本件另定分类规则。
 *
 * 为什么统计与裁决分件：裁决件产出次序与归属，统计件只做只读汇总；若统计内嵌裁决，
 * 改裁决口径时容易漏改统计口径，两件解耦后各自单测。
 */
object BidiStatsSnap {

    /** 对 [text] 出快照；[baseDirection] 与裁决入口同口径，缺省左向。 */
    fun snapshot(text: String, baseDirection: Direction = Direction.LTR): BidiStats {
        if (text.isEmpty()) return BidiStats.EMPTY

        val runs = BidiRuns.split(text, baseDirection)
        var ltr = 0
        var rtl = 0
        var neutral = 0
        var digit = 0
        var punct = 0
        var assumed = 0

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val classified = DirectionClassifier.classify(cp)
            when (classified.direction) {
                Direction.LTR -> ltr++
                Direction.RTL -> rtl++
                Direction.NEUTRAL -> neutral++
                Direction.DIGIT -> digit++
                Direction.PUNCT -> punct++
            }
            if (classified.assumed) assumed++
            i += Character.charCount(cp)
        }

        val reordered = BidiReorder.reorder(text, baseDirection)
        val clampedCount = if (reordered.clamped) 1 else 0
        val avg = if (runs.isEmpty()) 0.0 else text.length.toDouble() / runs.size

        return BidiStats(
            runCount = runs.size,
            ltrChars = ltr,
            rtlChars = rtl,
            neutralChars = neutral,
            digitChars = digit,
            punctChars = punct,
            neutralRunCount = runs.count { it.neutralRun },
            assumedCount = assumed,
            clampedCount = clampedCount,
            avgRunLength = avg,
        )
    }
}
