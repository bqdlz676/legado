package io.legado.app.ui.book.read.page.provider

import io.legado.app.core.text.layout.footnote.NoteRef
import io.legado.app.core.text.layout.footnote.PlacedNote
import io.legado.app.ui.book.read.ink.FootnoteEntry
import io.legado.app.ui.book.read.ink.InkFootnoteJumpCore

/**
 * 脚注来源桥：正文注号 → 注文文本映射落到实处。
 *
 * 〔口径〕
 * - 注文来源：章正文经 [InkFootnoteAnchor.extract] 抽条目（id / label / 注文），上标跨度由
 *   [InkFootnoteJumpCore.index] 回查；按 id 配对成 [NoteRef]，注文原文直带，桥内不裁切、不改写。
 * - 注文缺失确定行为：条目注文为空 / 有上标无注文 → 仍登记锚点但注文置空，记一条脚注层
 *   掉线痕；面板回落只显示标号，不造占位注文、不猜内容、不出空白态。
 * - 引擎页脚排布结果（[PlacedNote]）回注 app 脚注列：`ref.noteText` 原样映射成 [FootnoteEntry]。
 *
 * 〔边界〕本桥只装配 core 公共入口与既有 ink 抽取件，不改内核、不碰测试断言。
 */
object ChapterNoteBridge {

    /** 章正文 → 引擎脚注锚清单；无注 / 抽取为空返回空表。 */
    fun refsOf(chapterText: String): List<NoteRef> {
        if (chapterText.isBlank()) return emptyList()
        val index = InkFootnoteJumpCore.index(chapterText)
        if (index.entries.isEmpty()) return emptyList()
        val byId = index.entries.associateBy { it.id }
        val refs = ArrayList<NoteRef>(index.refSpans.size)
        index.refSpans.forEach { span ->
            val entry = byId[span.id] ?: return@forEach
            val noteText = entry.text.trim()
            if (noteText.isEmpty()) {
                // 有号无注文：锚点照登，注文置空；掉线经桥接留痕，面板回落标号口径。
                CoreEngineBridge.recordPaginate(
                    "ChapterNoteBridge",
                    "footnote: note text missing: id=${entry.id}",
                    "FootnoteLabelOnly",
                )
            }
            refs.add(
                NoteRef(
                    anchorOrdinal = span.start,
                    mark = entry.label,
                    noteId = entry.id,
                    noteText = noteText,
                ),
            )
        }
        return refs
    }

    /** 引擎页脚注 → app 脚注条目；注文空条目保留并标空，交面板回落标号口径。 */
    fun entriesOf(placed: List<PlacedNote>): List<FootnoteEntry> {
        if (placed.isEmpty()) return emptyList()
        return placed.map { note ->
            FootnoteEntry(
                id = note.ref.noteId,
                label = note.ref.mark,
                text = note.ref.noteText,
            )
        }
    }
}
