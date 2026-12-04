package io.legado.app.core.text.layout.coordinate

/**
 * 段长表：`chapters[chapter][paragraph]` 为该段字数，由分页 / 分段包注入；本层不猜段长。
 *
 * 表在构造时压成前缀起点，传入即视为只读——后续段长变化必须由调用方重建新表，
 * 禁止原地改字数，否则同一全局序会对应两套三段式。空表总字数为 0，定位一律返 null。
 */
class SegmentTable(val chapters: List<List<Int>>) {

    /** 每章首段之前累计字数：`chapterStart[c]` 即第 c 章首字全局序。 */
    private val chapterStart: List<Int>

    /** 每段首字起点：`paraStart[c][p]` 即第 c 段首字全局序。 */
    private val paraStart: List<List<Int>>

    /** 全书总字数；空表为 0。 */
    val totalChars: Int

    init {
        val cStart = ArrayList<Int>(chapters.size)
        val pStart = ArrayList<List<Int>>(chapters.size)
        var acc = 0
        for (ch in chapters) {
            cStart += acc
            val pStartInCh = ArrayList<Int>(ch.size)
            for (len in ch) {
                pStartInCh += acc
                acc += len.coerceAtLeast(0)
            }
            pStart += pStartInCh
        }
        chapterStart = cStart
        paraStart = pStart
        totalChars = acc
    }

    /** 段首全局序号；章 / 段越界返 null。 */
    fun paragraphStart(chapter: Int, paragraph: Int): Int? {
        if (chapter !in chapters.indices) return null
        if (paragraph !in chapters[chapter].indices) return null
        return paraStart[chapter][paragraph]
    }

    /** 段字数；章 / 段越界返 null。 */
    fun paragraphLength(chapter: Int, paragraph: Int): Int? {
        if (chapter !in chapters.indices) return null
        if (paragraph !in chapters[chapter].indices) return null
        return chapters[chapter][paragraph]
    }

    /** 全局序号反查三段式；n 越界返 null（钳制与标位由 [Ordinal.fromGlobal] 负责）。 */
    fun locate(global: Int): Ordinal? {
        if (totalChars == 0 || global < 0 || global >= totalChars) return null
        for (c in chapters.indices) {
            val ch = chapters[c]
            var within = global - chapterStart[c]
            for (p in ch.indices) {
                if (within < ch[p]) return Ordinal(c, p, within)
                within -= ch[p]
            }
        }
        return null
    }
}

/**
 * 全书字符三段式定位：章 / 段 / 段内字序，均从 0 起。
 *
 * 全局序号与三段式互转必须经注入的 [SegmentTable]：跨包只认同一套表算出的全局序，
 * 避免各包各算段长导致同一个字两套坐标。[clamped] 为 true 表示原值越界、已被钳到
 * 最近合法边界，调用方不得再把它当精确锚点回贴正文。
 */
data class Ordinal(
    val chapter: Int,
    val paragraph: Int,
    val charInParagraph: Int,
    val clamped: Boolean = false,
) {

    /** 三段式字典序；与表内全局序同序（章 → 段 → 字），供区间在无表时先排次序。 */
    operator fun compareTo(other: Ordinal): Int {
        chapter.compareTo(other.chapter).let { if (it != 0) return it }
        paragraph.compareTo(other.paragraph).let { if (it != 0) return it }
        return charInParagraph.compareTo(other.charInParagraph)
    }

    /** 钳到表内最近合法三段式；未越界返回自身，任一维越界即置 [clamped]。 */
    fun normalized(table: SegmentTable): Ordinal {
        if (table.chapters.isEmpty()) return copy(clamped = true)

        val chapterBad = chapter !in table.chapters.indices
        val c = chapter.coerceIn(0, table.chapters.lastIndex)
        val paragraphBad = paragraph !in table.chapters[c].indices
        val p = paragraph.coerceIn(0, table.chapters[c].lastIndex)
        val len = table.chapters[c][p]
        // 字序允许取到段长：等于段长即半开区间的排他尾端哨兵，仍属合法边界。
        val charBad = charInParagraph !in 0..len
        val k = charInParagraph.coerceIn(0, len)

        if (chapterBad || paragraphBad || charBad) return Ordinal(c, p, k, clamped = true)
        return this
    }

    /** 三段式 → 全局序号；先钳制到合法边界再算，保证返回值落在 [0, totalChars) 内。 */
    fun toGlobal(table: SegmentTable): Int {
        val n = normalized(table)
        val start = table.paragraphStart(n.chapter, n.paragraph) ?: return 0
        return start + n.charInParagraph
    }

    companion object {

        /** 全局序号 → 三段式；n 越界钳到首 / 尾字并标 [clamped]，空表返 (0,0,0) 并标位。 */
        fun fromGlobal(table: SegmentTable, n: Int): Ordinal {
            if (table.totalChars == 0) return Ordinal(0, 0, 0, clamped = true)
            val clampedN = n.coerceIn(0, table.totalChars - 1)
            val hit = table.locate(clampedN)!!
            return if (clampedN != n) hit.copy(clamped = true) else hit
        }
    }
}
