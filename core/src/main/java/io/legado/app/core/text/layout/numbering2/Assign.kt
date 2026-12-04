package io.legado.app.core.text.layout.numbering2

/**
 * 待编号条目：种类名 + 所属章号。
 *
 * @property kindName 种类原文写法；解析回落留痕落在 [AssignedEntry]。
 * @property chapter 章号；null 表示章号缺失，编排归章 0 并标 [AssignedEntry.orphanChapter]。
 */
data class NumberItem(
    val kindName: String?,
    val chapter: Int?,
)

/**
 * 编号分配结果单条。
 *
 * @property slot 入参序号（0 基），供重复号两处位置回指。
 * @property kind 裁决后的种类。
 * @property chapter 所属章号；缺章号归 0。
 * @property number 1 基编号。
 * @property label 成串编号文本；分项包在全角括号内。
 * @property schemeTag 体制标签（perChapter / global / styled），见 [Scheme.tagOf]。
 * @property invalid 种类或体制回落留痕。
 * @property assumed 种类或体制名未识别、按默认假设采用。
 * @property orphanChapter 章号缺失，归章 0 仍参与编号。
 * @property overCap 编号超可注入上限；仍给号，不截断不拒编。
 */
data class AssignedEntry(
    val slot: Int,
    val kind: Kind,
    val chapter: Int,
    val number: Int,
    val label: String,
    val schemeTag: String,
    val invalid: Boolean,
    val assumed: Boolean,
    val orphanChapter: Boolean,
    val overCap: Boolean,
)

/**
 * 一趟编号分配结果：条目序列与空集留痕。
 *
 * @property entries 分配后的编号条目，顺序与入参一致。
 * @property empty 入参条目为空标 empty；空集不产条目。
 */
data class Assignment(
    val entries: List<AssignedEntry>,
    val empty: Boolean,
)

/**
 * 编号分配内核：纯函数，不持有顺序状态；同一份输入两次分配逐字相同。
 *
 * 〔口径〕同种类独立递增；章号缺失归章 0 仍编号（缺章号不许导致图表引用不到）；
 * 编号超上限标 overCap 但仍给号；条目为空标 empty 返空表。本件只算编号与成串，
 * 不画图表注、不接正文锚点。
 */
object NumberingAssign {

    /** 编号可注入上限：超过此值标 overCap；默认 9999。 */
    const val NUMBER_CAP: Int = 9999

    /**
     * 逐项分配编号。
     *
     * @param items 待编号条目表；空表标 [Assignment.empty] 返空表。
     * @param scheme 体制解析回执；回落留痕并入条目 invalid / assumed。
     */
    fun assign(items: List<NumberItem>, scheme: Scheme.Resolution): Assignment {
        if (items.isEmpty()) {
            return Assignment(entries = emptyList(), empty = true)
        }

        val chapterCounters = mutableMapOf<Pair<Kind, Int>, Int>()
        val globalCounters = mutableMapOf<Kind, Int>()
        val restart = scheme.scheme == Scheme.PER_CHAPTER
        val entries = mutableListOf<AssignedEntry>()

        items.forEachIndexed { slot, item ->
            val kindRes = Kind.parse(item.kindName)
            val orphan = item.chapter == null
            val chapter = item.chapter ?: 0

            val previous = if (restart) {
                chapterCounters.getOrPut(kindRes.kind to chapter) { 0 }
            } else {
                globalCounters.getOrPut(kindRes.kind) { 0 }
            }
            val number = previous + 1
            if (restart) {
                chapterCounters[kindRes.kind to chapter] = number
            } else {
                globalCounters[kindRes.kind] = number
            }

            val overCap = number > NUMBER_CAP
            entries += AssignedEntry(
                slot = slot,
                kind = kindRes.kind,
                chapter = chapter,
                number = number,
                label = render(kindRes.kind, number, scheme.scheme),
                schemeTag = Scheme.tagOf(scheme.scheme),
                invalid = kindRes.invalid || scheme.invalid,
                assumed = kindRes.assumed || scheme.assumed,
                orphanChapter = orphan,
                overCap = overCap,
            )
        }

        return Assignment(entries = entries, empty = false)
    }

    /** 成串：分项包全角括号，其余种类前缀 + 数字；字形随体制切换。 */
    private fun render(kind: Kind, n: Int, scheme: Scheme): String {
        val numeral = if (scheme == Scheme.ROMAN_STYLE) styledNumeral(n) else n.toString()
        return if (kind == Kind.ITEM) "（$numeral）" else Kind.prefixOf(kind) + numeral
    }

    /** 套式字形：≤9999 汉字，否则回落阿拉伯数字。 */
    private fun styledNumeral(n: Int): String =
        if (n in 1..NUMBER_CAP) han(n) else n.toString()

    /** 1..9999 简单汉字数字展开；缺位补「零」，十几省首「一」。 */
    private fun han(n: Int): String {
        if (n < 10) return DIGITS[n].toString()
        val units = arrayOf("千", "百", "十", "")
        val digits = intArrayOf(n / 1000, (n / 100) % 10, (n / 10) % 10, n % 10)
        val sb = StringBuilder()
        var pendingZero = false
        for (i in 0..3) {
            val d = digits[i]
            if (d == 0) {
                if (sb.isNotEmpty()) pendingZero = true
                continue
            }
            if (pendingZero) {
                sb.append("零")
                pendingZero = false
            }
            val unit = units[i]
            if (unit == "十" && d == 1 && sb.isEmpty()) {
                sb.append("十")
            } else {
                sb.append(DIGITS[d]).append(unit)
            }
        }
        return sb.toString()
    }

    private const val DIGITS = "零一二三四五六七八九"
}
