package io.legado.app.core.lexicon.skeleton

/**
 * 卷篇骨架检索门面：正向区间表 [SkeletonIndex] + 负向缺口表 [GapIndex] 合并裁决。
 *
 * 命中口径（二分 + 区间含端点）：
 *  - 按 startLine 二分找最后一条起点 ≤ 行号的卷；行号 ≤ 该卷 endLine 才算命中，区间两端都归属本卷；
 *  - 行号落在两卷之间 / 表外：返回 null，不回退邻卷（缺口段不许借邻卷充数）；
 *  - 命中卷在缺口清单内：返回 null，由上层走缺口 / 未入账分支；
 *  - 书未入账：返回 null，不抛。
 *
 * 为什么二分而不是线性扫：骨架表三千条量级，单次反查 O(log n)；典故 / 注疏按行批量回查卷次时，
 * 线性扫的累计成本随行数线性放大，二分把每趟压到对数级。
 */
class SkeletonLookup private constructor(
    private val skeleton: SkeletonIndex,
    private val gaps: GapIndex,
) {
    /** 行号 → 所属卷；未命中 / 缺口卷 / 表外均返 null。 */
    fun volumeAt(book: String, line: Int): VolumeRow? {
        val rows = skeleton.volumesOf(book)
        if (rows.isEmpty()) return null

        var lo = 0
        var hi = rows.size - 1
        var hit = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (rows[mid].startLine <= line) {
                hit = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (hit < 0) return null
        val row = rows[hit]
        // 行号超过本卷结束行：落在区间缺口 / 两卷之间，不向前借上一卷。
        if (line > row.endLine) return null
        if (gaps.isGap(book, row.volumeNo)) return null
        return row
    }

    /** 卷次号 → 卷记录；缺口卷返 null。 */
    fun volumeOf(book: String, volumeNo: String): VolumeRow? =
        skeleton.volumesOf(book)
            .firstOrNull { it.volumeNo == volumeNo }
            ?.takeUnless { gaps.isGap(book, it.volumeNo) }

    /** 已入账书名清单。 */
    fun books(): List<String> = skeleton.books()

    /** 某书卷表（原样返回，不做缺口过滤；缺口裁决归 [volumeAt] / [volumeOf]）。 */
    fun volumesOf(book: String): List<VolumeRow> = skeleton.volumesOf(book)

    companion object {
        /** 装配：两张已解析索引合并；索引内部只读，可重复查询。 */
        fun build(skeleton: SkeletonIndex, gaps: GapIndex): SkeletonLookup =
            SkeletonLookup(skeleton, gaps)

        /** 文本口径便捷构造：解析两张 TSV 文本后合并。 */
        fun parse(skeletonText: String, gapText: String): SkeletonLookup =
            build(SkeletonIndex.parse(skeletonText), GapIndex.parse(gapText))
    }
}
