package io.legado.app.help.chrono

/**
 * 流水线第一段 · 纪年锚定（切片-05 §「纪年换算 + 人物年代」）。
 *
 * 三段流水线：纪年锚定 → 同名分朝代 → 地图出口。本段只做「章节文本 / 书名 → 公元年区间」的纯计算：
 *  - 强锚定：王公纪年 / 年号 / 公元直书 → 单年；
 *  - 弱区间：人物生卒 / 地名年代旁证 → 区间；
 *  - 书名兜底：正文无纪年时，按典籍记史区间给区间锚定（《左传》→ -722~-453）；
 *  - 都锚不到：[EraAnchorResult.UNKNOWN]，展示「年代未定」，不猜年份、不留空白态。
 *
 * 纯 Kotlin / 纯 JVM，不持 Android Context；换算口径复用 [Chronology]，不在此另立年表。
 */
data class EraAnchorResult(
    val year: Int?,
    val range: IntRange?,
    val state: String?,
    val label: String?,
    val confidence: String,
    val weak: Boolean,
    val anchored: Boolean,
) {
    /** 锚定年代所属朝代图层名；无锚定返回 null，不猜。 */
    val era: String? get() {
        val v = year ?: range?.first ?: return null
        return Chronology.dynastyOf(v)
    }

    /**
     * 展示标签：锚定给「朝代 · 公元年 / 区间」；未锚定明示「年代未定」。
     * 为什么不返回 null：气泡 / 地图空态都需要一句可读文案兜底，null 会把空白态漏回 UI。
     */
    val displayLabel: String
        get() = if (!anchored) UNKNOWN_LABEL else buildString {
            era?.let { append(it).append(" · ") }
            val y = year
            when {
                y != null -> append(Chronology.yearLabel(y))
                range != null -> append("${fmtYear(range.first)}—${fmtYear(range.last)}")
                else -> append(UNKNOWN_LABEL)
            }
        }

    private fun fmtYear(y: Int): String = if (y <= 0) "前${-y}" else "公元$y"

    companion object {
        /** 未锚定兜底文案：锚不到年代时明示，不空白、不猜。 */
        const val UNKNOWN_LABEL = "年代未定"

        /** 全空锚点：无年、无区间、无朝代，下游按未锚定处理。 */
        val UNKNOWN = EraAnchorResult(null, null, null, null, "low", false, false)
    }
}

object EraAnchor {

    /**
     * 书名 → 记史区间兜底（弱锚定，规格示例：读《左传》锚 -722~-453）。
     * 只在正文纪年 / 人物旁证都落不到时才用；区间是典籍记史跨度，不是单年，不能当精确年选层。
     */
    private val bookSpans: List<Pair<Regex, IntRange>> = listOf(
        Regex("左传|春秋") to -722..-453,
        Regex("史记") to -202..8,
        Regex("三国志|三国") to 220..280,
        Regex("资治通鉴") to -475..960,
    )

    /**
     * 从章节文本 + 书名锚定年代。
     *
     * @param text       章节正文（可空 / 可空白）
     * @param bookTitle  当前书名 / 章名（书名级兜底用，可空）
     * @param knownState 已知国名（《春秋》本位鲁，可空）
     * @return 锚定结果；四段证据都落空时返回 [EraAnchorResult.UNKNOWN]
     */
    fun anchor(text: String, bookTitle: String? = null, knownState: String? = null): EraAnchorResult {
        val candidates = Chronology.anchorCandidates(text.orEmpty(), knownState)

        // 1. 强锚定：能定到单年的王公 / 年号 / 公元直书优先于一切旁证
        candidates.firstOrNull { it.year != null && !it.weak }?.let { g ->
            val y = g.year ?: return@let
            return EraAnchorResult(y, y..y, g.state, g.label, g.confidence, false, true)
        }
        // 2. 弱区间：人物生卒 / 地名年代旁证给出在位 / 存在跨度
        candidates.firstOrNull { it.from != null && it.to != null && !it.weak }?.let { g ->
            val from = g.from ?: return@let
            val to = g.to ?: return@let
            return EraAnchorResult(null, from..to, g.state, g.label, g.confidence, false, true)
        }
        // 3. 书名级兜底：正文无纪年时，按典籍记史区间落一条弱区间锚定
        val title = bookTitle?.trim().orEmpty()
        if (title.isNotEmpty()) {
            bookSpans.firstOrNull { it.first.containsMatchIn(title) }?.let { (_, span) ->
                return EraAnchorResult(null, span, knownState, title, "weak-book", false, true)
            }
        }
        // 4. 干支孤证：六十年一循环，单靠干支定不到年，只标 weak，不写锚点年
        candidates.firstOrNull { it.weak }?.let { g ->
            return EraAnchorResult(null, null, g.state, g.label, g.confidence, true, false)
        }
        return EraAnchorResult.UNKNOWN
    }
}
