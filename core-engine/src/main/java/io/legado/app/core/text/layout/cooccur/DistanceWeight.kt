package io.legado.app.core.text.layout.cooccur

import kotlin.math.abs

/**
 * 距离档位：同句 > 同段 > 相邻段 > 同页 > 同章；跨章不共现。
 *
 * 枚举只表达「两条提及挨得多近」，权重数值由 [DistanceWeight] 注入，
 * 档位本身不绑死分数，上层可按人物线 / 地名线场景调倍率。
 */
enum class DistanceTier(val tierName: String) {
    SAME_SENTENCE("同句"),
    SAME_PARAGRAPH("同段"),
    ADJACENT_PARAGRAPH("相邻段"),
    SAME_PAGE("同页"),
    SAME_CHAPTER("同章"),
}

/**
 * 距离权重表：五档权重可整体注入；表外档位回退内置口径。
 *
 * @param weights 档位 → 权重（非负实数；权重写倍数，不写百分比）。
 * @param pageParagraphSpan 同页按相邻段窗口估：段间距 ≤ 该值落同页。提及不带页号，
 *   分页归排版层，本层只做几何近似，窗口大小可由上层按每页段落数注入。
 */
class DistanceWeight(
    private val weights: Map<DistanceTier, Double> = defaultWeights,
    private val pageParagraphSpan: Int = DEFAULT_PAGE_SPAN,
) {
    companion object {
        /** 内置权重：同句 100、同段 60、相邻段 35、同页 15、同章 5；相邻段夹在同段与同页之间。 */
        val defaultWeights: Map<DistanceTier, Double> = mapOf(
            DistanceTier.SAME_SENTENCE to 100.0,
            DistanceTier.SAME_PARAGRAPH to 60.0,
            DistanceTier.ADJACENT_PARAGRAPH to 35.0,
            DistanceTier.SAME_PAGE to 15.0,
            DistanceTier.SAME_CHAPTER to 5.0,
        )

        /** 默认同页窗口：段差 1~2 段视为同页（段差 1 已单列相邻段档）。 */
        const val DEFAULT_PAGE_SPAN = 2
    }

    /** 两提及是否同章；跨章在 [weightOf] 直接落 0，不进任何档位。 */
    fun sameChapter(a: MentionSpan, b: MentionSpan): Boolean =
        a.chapterIndex == b.chapterIndex

    /**
     * 判档；跨章返回 null。段间距取绝对值，左右相邻对称。
     *
     * 口径：同段内不同句为同段；段差 1 为相邻段；段差 ≤ [pageParagraphSpan] 为同页；
     * 余者同章。句级比较先于段级；字偏移不参与判档，同句内先后不改变共现远近。
     */
    fun tierOf(a: MentionSpan, b: MentionSpan): DistanceTier? {
        if (!sameChapter(a, b)) return null
        val paraGap = abs(a.paragraphIndex - b.paragraphIndex)
        return when {
            a.paragraphIndex == b.paragraphIndex && a.sentenceIndex == b.sentenceIndex ->
                DistanceTier.SAME_SENTENCE
            a.paragraphIndex == b.paragraphIndex -> DistanceTier.SAME_PARAGRAPH
            paraGap == 1 -> DistanceTier.ADJACENT_PARAGRAPH
            paraGap <= pageParagraphSpan -> DistanceTier.SAME_PAGE
            else -> DistanceTier.SAME_CHAPTER
        }
    }

    /** 两提及取权；跨章或表外档位返回 0。权重为负的注入值按 0 兜底，避免反向加分。 */
    fun weightOf(a: MentionSpan, b: MentionSpan): Double = weightOf(tierOf(a, b))

    /** 档位取权重复用入口；跨章档位为 null 时返回 0。 */
    fun weightOf(tier: DistanceTier?): Double {
        if (tier == null) return 0.0
        val raw = weights[tier] ?: defaultWeights.getValue(tier)
        return if (raw < 0.0) 0.0 else raw
    }
}
