package io.legado.app.core.bookendsheet.endnote

/**
 * 单章切片：assemble 的输入单元。text 为章内原文，endOffset 为该章在全书中的结束偏移。
 */
data class ChapterSlice(
    val index: Int,
    val title: String,
    val text: String,
    val endOffset: Int
)

/**
 * 章末注释区聚合器：把多章切片抽成注释段落，规则全部内聚在本 object，便于逐项单测。
 */
object EndNoteAssembler {

    // 每章最多进入注释区的行数；超出截断，防止单章正文把书末附页撑爆。
    const val MAX_LINES_PER_CHAPTER = 40

    // 行分隔正则：兼容 \n 与 \r\n，纯 stdlib 拆分，不依赖 java.io / java.time。
    private val LINE_SPLIT_REGEX = Regex("\r\n?|\n")

    /** 聚合报告：blankCount 记全空白章数量，dupCount 记被去重的重复行数量。 */
    data class AssembleReport(
        val sections: List<EndNoteSection>,
        val blankCount: Int,
        val dupCount: Int
    )

    /**
     * 按 index 升序聚合章节为注释区条目。nowMs 为时间注入位，本实现不读系统时钟。
     */
    fun assemble(bookId: String, chapters: List<ChapterSlice>, nowMs: Long): List<EndNoteSection> =
        assembleReport(bookId, chapters, nowMs).sections

    /** 带统计的聚合入口：主签名只返回条目，统计从此处取，两种用法都兼容。 */
    fun assembleReport(bookId: String, chapters: List<ChapterSlice>, nowMs: Long): AssembleReport {
        var blankCount = 0
        var dupCount = 0
        val sections = chapters
            .sortedBy { it.index } // 按章序升序，保证注释区与目录阅读顺序一致
            .mapNotNull { slice ->
                val rawLines = LINE_SPLIT_REGEX.split(slice.text)
                if (rawLines.all { it.isBlank() }) {
                    blankCount++ // 全空白章跳过输出，但仍计入 blank 数用于上层告警
                    return@mapNotNull null
                }
                val kept = mutableListOf<String>()
                val seen = mutableSetOf<String>()
                var previousBlank = false
                for (raw in rawLines) {
                    val line = raw.trim() // 注释行统一去首尾空白，避免不可见字符造成伪重复
                    if (line.isEmpty()) {
                        if (previousBlank) continue // 连续空行折叠为段界：只保留一段空行
                        previousBlank = true
                        kept += ""
                        continue
                    }
                    previousBlank = false
                    if (!seen.add(line)) {
                        dupCount++ // 同章重复行只留首现，重复件计 dup
                        continue
                    }
                    kept += line
                }
                val lines = kept.take(MAX_LINES_PER_CHAPTER) // 每章最多 40 行，超出截断
                val title = slice.title.ifBlank { "第${slice.index + 1}章" } // title 为空回退默认章名
                EndNoteSection(
                    id = "$bookId#ch${slice.index}",
                    bookId = bookId,
                    chapterIndex = slice.index,
                    title = title,
                    lines = lines,
                    anchorOffset = slice.endOffset
                )
            }
        return AssembleReport(sections, blankCount, dupCount)
    }
}
