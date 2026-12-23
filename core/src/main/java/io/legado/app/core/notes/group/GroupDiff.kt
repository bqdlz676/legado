package io.legado.app.core.notes.group

import io.legado.app.core.notes.model.NoteEntry
import io.legado.app.core.notes.model.NoteKind

/**
 * 两次分组（旧 → 新）的差异：新增 / 删除 / 改批注三类。
 *
 * @property added 新表有、旧表无的笔记。
 * @property removed 旧表有、新表无的笔记。
 * @property changed 身份一致而批注去空白后不同的笔记。
 */
data class GroupDiff(
    val added: List<NoteEntry>,
    val removed: List<NoteEntry>,
    val changed: List<NoteChange>,
) {

    /** 一条改批注记录：定位沿用新表，旧 / 新批注分账留存。 */
    data class NoteChange(
        val kind: NoteKind,
        val chapterIndex: Int,
        val charStart: Int,
        val charEnd: Int,
        val oldNote: String?,
        val newNote: String?,
    )

    val isEmpty: Boolean get() =
        added.isEmpty() && removed.isEmpty() && changed.isEmpty()

    companion object {

        /** 身份键：章序:起点:终点:摘录；批注文本只参与「改」判定，不参与身份匹配。 */
        private fun keyOf(entry: NoteEntry): String {
            val s = entry.span
            return "${s.chapterIndex}:${s.charStart}:${s.charEnd}:${s.excerpt}"
        }

        /**
         * 对账旧 / 新两批有效笔记。非法件两表都不入账；
         * 键一致而批注去空白后不同才记为 [changed]，仅种类变化不在本单差异口径内。
         */
        fun diff(oldEntries: List<NoteEntry>, newEntries: List<NoteEntry>): GroupDiff {
            val old = oldEntries.filter { it.valid }.associateBy { keyOf(it) }
            val new = newEntries.filter { it.valid }.associateBy { keyOf(it) }

            val added = new.values.filter { !old.containsKey(keyOf(it)) }
            val removed = old.values.filter { !new.containsKey(keyOf(it)) }

            val changed = old.keys.intersect(new.keys).mapNotNull { k ->
                val oldEntry = old.getValue(k)
                val newEntry = new.getValue(k)
                if (oldEntry.trimmedNote == newEntry.trimmedNote) return@mapNotNull null
                NoteChange(
                    kind = newEntry.kind,
                    chapterIndex = newEntry.span.chapterIndex,
                    charStart = newEntry.span.charStart,
                    charEnd = newEntry.span.charEnd,
                    oldNote = oldEntry.trimmedNote,
                    newNote = newEntry.trimmedNote,
                )
            }
            return GroupDiff(added = added, removed = removed, changed = changed)
        }
    }
}
