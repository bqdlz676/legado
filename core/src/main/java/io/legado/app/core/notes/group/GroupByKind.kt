package io.legado.app.core.notes.group

import io.legado.app.core.notes.model.NoteEntry
import io.legado.app.core.notes.model.NoteKind

/**
 * 按四类再分的一组笔记；某类一件没有就不出该组，不占位空桶。
 *
 * @property kind 本桶笔记类别。
 * @property entries 桶内有效笔记，保持入参次序。
 */
data class GroupByKind(
    val kind: NoteKind,
    val entries: List<NoteEntry>,
) {

    val entryCount: Int get() = entries.size

    companion object {

        /**
         * 四类分桶：固定按 [NoteKind.ORDERED] 次序输出；空桶省略。
         * 非法件不进任何类桶。
         */
        fun split(entries: List<NoteEntry>): List<GroupByKind> {
            val valid = entries.filter { it.valid }
            return NoteKind.ORDERED.mapNotNull { kind ->
                val bucket = valid.filter { it.kind == kind }
                if (bucket.isEmpty()) null else GroupByKind(kind, bucket)
            }
        }
    }
}
