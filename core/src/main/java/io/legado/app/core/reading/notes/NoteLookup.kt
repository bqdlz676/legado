package io.legado.app.core.reading.notes

import io.legado.app.core.data.source.DegradationLog

/**
 * 注疏定位查询门面：在 [NoteIndex] 之上暴露按书、按行、按区间与分类计数的只读查询。
 *
 * 契约：锚只用 `book + line`（+charOffset），不依赖卷篇骨架、句读、人物层；
 * 查询返回快照副本，上层改不动索引内部表。
 */
class NoteLookup(private val index: NoteIndex) {

    /** 某书某行锚点；未入账返空表。 */
    fun at(book: String, line: Int): List<NoteAnchor> = index.anchorsAt(book, line)

    /** 某书 [fromLine, toLine] 闭区间锚点，行升序；端点含边界。 */
    fun range(book: String, fromLine: Int, toLine: Int): List<NoteAnchor> =
        index.range(book, fromLine, toLine)

    /** 某书五类分计；未入账五类全零。返回不可变快照。 */
    fun counts(book: String): Map<NoteKind, Int> {
        val acc = NoteKind.entries.associateWith { 0 }.toMutableMap()
        index.allAnchors(book).forEach { acc[it.kind] = acc.getValue(it.kind) + 1 }
        return acc.toMap()
    }

    companion object {
        /** 便捷装载：索引构造收进门面；参数口径同 [NoteIndex.build]。 */
        fun parse(
            relPaths: List<String>,
            load: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
        ): NoteLookup = NoteLookup(NoteIndex.build(relPaths, load, log))
    }
}
