package io.legado.app.core.a2.strokes2

/**
 * 按笔画排序：同笔画再按部首序，部首缺失置末标 noRadical。
 *
 * 为什么比较器显式分三级：笔画是主键，部首是同画内的次序口径，字符码点是两级都
 * 打平时的稳定兜底；不混在一个比较函数里，避免同画字堆成随机次序。
 */

/**
 * 待排序条目：字、笔画数、部首（缺省传 null）。
 *
 * @param strokes 由笔画表查出的笔画数；表外字不应进入排序，交由上层先过滤
 * @param radical 部首名；null 表示部首缺失，排序时置末
 */
data class StrokeEntry(
    val char: Char,
    val strokes: Int,
    val radical: String?,
)

/** 排序后条目：原条目 + 部首缺失标记。 */
data class SortedStroke(
    val entry: StrokeEntry,
    val noRadical: Boolean,
)

/**
 * 排序结果。
 *
 * @param entries 排序后的条目序列
 * @param noRadicalCount 部首缺失条目数（按条目计）
 */
data class StrokeSortResult(
    val entries: List<SortedStroke>,
    val noRadicalCount: Int,
)

/**
 * 笔画排序器。
 *
 * 稳定性口径：笔画 → 部首名次 → 字符码点三级全序，任意两键都可比，结果不依赖
 * 输入顺序与哈希；同输入两次调用结果可复现。
 */
object StrokeSorter {

    /** 部首先后次序（部首序精简表）；名次越小越靠前。 */
    private val RADICAL_ORDER: Map<String, Int> = mapOf(
        "人" to 1, "口" to 2, "土" to 3, "山" to 4, "日" to 5, "木" to 6,
        "水" to 7, "火" to 8, "田" to 9, "白" to 10, "目" to 11, "石" to 12,
        "禾" to 13, "金" to 14, "鱼" to 15,
    )

    /**
     * 排序入口。
     *
     * 比较链：笔画升序 → 部首名次升序 → 字符码点升序；部首 null 者同画内置于
     * 有部首条目之后，并在结果里标 noRadical。
     */
    fun sort(entries: List<StrokeEntry>): StrokeSortResult {
        val ordered = entries.sortedWith(comparator)
        val noRadical = ordered.count { it.radical == null }
        return StrokeSortResult(
            entries = ordered.map { SortedStroke(it, noRadical = it.radical == null) },
            noRadicalCount = noRadical,
        )
    }

    /** 三级比较器；null 部首恒排非 null 之后；笔画与部首两级键相等时按字符码点兜底，保证全序且不依赖输入顺序。 */
    private val comparator: Comparator<StrokeEntry> = Comparator { a, b ->
        val byStroke = a.strokes.compareTo(b.strokes)
        if (byStroke != 0) return@Comparator byStroke
        val ra = a.radical
        val rb = b.radical
        if (ra == null && rb == null) return@Comparator a.char.compareTo(b.char)
        if (ra == null) return@Comparator 1
        if (rb == null) return@Comparator -1
        val byRadical = radicalRank(ra).compareTo(radicalRank(rb))
        if (byRadical != 0) return@Comparator byRadical
        a.char.compareTo(b.char)
    }

    /** 未登记的部首名次压到末位，不挤掉已登记部首。 */
    private fun radicalRank(radical: String): Int = RADICAL_ORDER[radical] ?: Int.MAX_VALUE
}
