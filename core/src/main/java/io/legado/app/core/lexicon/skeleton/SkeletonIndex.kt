package io.legado.app.core.lexicon.skeleton

/**
 * 卷篇骨架区间表：吃 `book_skeleton.tsv` 文本，按书分组的只读区间索引。
 *
 * 为什么纯文本入参：core 零平台依赖、不读 assets / 文件系统；装配层负责读盘解码，把文本交进来，
 * 本件只做确定性解析与分组，可在纯 JVM 下单测（纯净闸 check-core-purity.py 机械判红反向依赖）。
 *
 * 解析口径（坏行兜底，不抛运行时异常）：
 *  - 列数 ≠ 7、书名空、起止行 / 字符数非整数、start > end：行进 [skipped] 计数，不进索引；
 *  - 空文本 / 全空行：返回空索引，books 为空表，skipped = 0；
 *  - 首行是表头（首列 `book`）直接跳过，不参与计数；
 *  - 每书按 startLine 升序凝固：二分查找的前提；同源表本有序，排序只兜底乱序输入。
 */
class SkeletonIndex private constructor(
    private val byBook: Map<String, List<VolumeRow>>,
    /** 解析时跳过的畸形行数；上层可据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
) {
    /** 已入账书名，按首次出现顺序。 */
    fun books(): List<String> = byBook.keys.toList()

    /** 某书骨架卷表；未入账返回空表（不返 null，避免上层空指针分支）。 */
    fun volumesOf(book: String): List<VolumeRow> = byBook[book].orEmpty()

    /** 骨架记录总条数（卷 / 篇 / 回合计），供统计对账。 */
    fun totalVolumes(): Int = byBook.values.sumOf { it.size }

    companion object {
        /** 列序：book volume_no volume_title start_line end_line char_count note。 */
        private const val COLUMNS = 7

        /** 全量解析：一次性分组凝固；坏行只计数，不抛出。 */
        fun parse(text: String): SkeletonIndex {
            val byBook = LinkedHashMap<String, MutableList<VolumeRow>>()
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
                val volumeNo = fields[1].trim()
                val title = fields[2].trim()
                val start = fields[3].trim().toIntOrNull()
                val end = fields[4].trim().toIntOrNull()
                val chars = fields[5].trim().toIntOrNull()
                val note = fields[6].trim()
                // 书名空 / 数值列不可解析 / 区间倒置：区间语义已不成立，进坏行计数。
                if (book.isEmpty() || start == null || end == null || chars == null || start > end) {
                    skipped++
                    return@forEach
                }
                val row = VolumeRow(book, volumeNo, title, start, end, chars, note)
                byBook.getOrPut(book) { mutableListOf() }.add(row)
            }

            byBook.values.forEach { rows -> rows.sortBy { it.startLine } }
            return SkeletonIndex(byBook, skipped)
        }
    }
}
