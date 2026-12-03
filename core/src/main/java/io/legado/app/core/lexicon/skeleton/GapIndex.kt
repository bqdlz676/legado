package io.legado.app.core.lexicon.skeleton

/**
 * 一条缺口记录：原表 `book expect_volume reason evidence_line`。
 *
 * @property book 书名。
 * @property expectVolume 缺口卷标签（原表多为「卷卷100」「吴志卷3」这类带前缀写法，不是纯数字号）。
 * @property reason 缺口类别，取值五类：缺卷 / 缺页 / 残文 / 卷次跳号 / 卷目与正文不符。
 * @property evidenceLine 证据行号；原表为空时为 null，不猜默认值。
 */
data class GapRow(
    val book: String,
    val expectVolume: String,
    val reason: String,
    val evidenceLine: Int?,
)

/**
 * 缺口卷索引：吃 `book_gaps.tsv` 文本，按书分组；供 [SkeletonLookup] 把缺口卷挡在命中之外。
 *
 * 为什么缺口要独立成表：骨架表只列入账卷，缺口是「应有无有」的负向清单；与正向区间表分开后，
 * 命中裁决先查区间、再查缺口，两层职责不混。坏行同样跳过计数，不抛。
 */
class GapIndex private constructor(
    private val byBook: Map<String, List<GapRow>>,
    /** 解析时跳过的畸形行数。 */
    val skipped: Int,
) {
    /** 有缺口记录的书名，按首次出现顺序。 */
    fun books(): List<String> = byBook.keys.toList()

    /** 某书缺口清单；无缺口返回空表。 */
    fun gapsOf(book: String): List<GapRow> = byBook[book].orEmpty()

    /** 某卷是否在缺口清单内；标签与卷次号按 [matches] 兜底对齐。 */
    fun isGap(book: String, volumeNo: String): Boolean =
        byBook[book].orEmpty().any { matches(it.expectVolume, volumeNo) }

    companion object {
        /** 列序：book expect_volume reason evidence_line。 */
        private const val COLUMNS = 4

        /** 全量解析：坏行进计数，不进缺口表。 */
        fun parse(text: String): GapIndex {
            val byBook = LinkedHashMap<String, MutableList<GapRow>>()
            var skipped = 0
            var headerSkipped = false

            text.split('\n').forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val fields = line.split('\t')
                if (!headerSkipped) {
                    headerSkipped = true
                    if (fields.firstOrNull() == "book") return@forEach
                }
                if (fields.size != COLUMNS) {
                    skipped++
                    return@forEach
                }
                val book = fields[0].trim()
                val expectVolume = fields[1].trim()
                val reason = fields[2].trim()
                val evidence = fields[3].trim().toIntOrNull()
                if (book.isEmpty() || expectVolume.isEmpty() || reason.isEmpty()) {
                    skipped++
                    return@forEach
                }
                byBook.getOrPut(book) { mutableListOf() }
                    .add(GapRow(book, expectVolume, reason, evidence))
            }
            return GapIndex(byBook, skipped)
        }

        /**
         * 标签 ↔ 卷次号对齐：先比原文相等；不等时按数字号兜底。
         * 为什么兜底：缺口标签常带「卷卷 / 志 / 篇」前缀，骨架卷次号是裸数字；只比原文会把同类缺口漏判。
         * 两侧数字串都非空且相等才算命中；任一侧无数字则不兜底，避免「卷三」误配「卷十三」。
         */
        internal fun matches(label: String, volumeNo: String): Boolean {
            if (label == volumeNo) return true
            val labelDigits = label.filter { it.isDigit() }
            val noDigits = volumeNo.filter { it.isDigit() }
            return labelDigits.isNotEmpty() && labelDigits == noDigits
        }
    }
}
