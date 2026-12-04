package io.legado.app.core.reading.notes

/**
 * 一条注疏锚点：定位只用 `book + line`（可选 [charOffset]），不卷进卷篇骨架与句读层。
 *
 * 字段口径回源 `reading/notes/nt*.tsv` 列序：`entry chapter lemma gloss type book line confidence`。
 *  - [noteId] ← entry；[lemma] ← lemma（被注字头/词）；[text] ← gloss（训诂句、反切、异文串等原始注文）；
 *  - [book] ← book（锚定正文所属文本）；[line] ← line；
 *  - [source] ← 装载时注入的表 relPath（出注表溯源，与锚定正文 [book] 区分）；
 *  - [charOffset] 源表暂无列，预留句读层接入后的字符偏移；现阶段恒 null。
 */
data class NoteAnchor(
    val book: String,
    val line: Int,
    val charOffset: Int? = null,
    val lemma: String,
    val text: String,
    val kind: NoteKind,
    val noteId: String,
    val source: String,
)
