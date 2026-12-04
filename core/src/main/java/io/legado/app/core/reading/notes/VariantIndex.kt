package io.legado.app.core.reading.notes

import java.util.TreeMap

/** 一条异文记录：原文串 / 异文串 / 出注本（锚定正文所属文本）+ 定位行与溯源 id。 */
data class Variant(
    val original: String,
    val variant: String,
    val source: String,
    val line: Int,
    val noteId: String,
)

/**
 * 异文专用索引：按 `book + line` 取对校串；本件不做字形归并（归并归上层字典层），
 * 也不判讹正，只把源表对校结果按锚点交出去。
 */
class VariantIndex private constructor(
    private val byBookLine: Map<String, TreeMap<Int, List<Variant>>>,
) {
    /** 某书某行的异文清单；未入账返空表（不返 null）。 */
    fun variantsOf(book: String, line: Int): List<Variant> =
        byBookLine[book]?.get(line).orEmpty()

    companion object {
        /** 从全量锚点筛 [NoteKind.VARIANT] 建表。 */
        fun from(anchors: List<NoteAnchor>): VariantIndex {
            val grouped = LinkedHashMap<String, TreeMap<Int, MutableList<Variant>>>()
            anchors.filter { it.kind == NoteKind.VARIANT }.forEach { a ->
                val v = Variant(
                    original = a.lemma,
                    variant = a.text,
                    source = a.book,
                    line = a.line,
                    noteId = a.noteId,
                )
                grouped.getOrPut(a.book) { TreeMap() }
                    .getOrPut(a.line) { mutableListOf() }
                    .add(v)
            }
            grouped.values.forEach { lines ->
                lines.values.forEach { row -> row.sortBy { it.noteId } }
            }
            val resolved: Map<String, TreeMap<Int, List<Variant>>> =
                grouped.mapValues { (_, lines) -> TreeMap<Int, List<Variant>>(lines) }
            return VariantIndex(resolved)
        }
    }
}
