package io.legado.app.core.notes.group

import io.legado.app.core.notes.model.NoteEntry
import io.legado.app.core.notes.model.NoteKind

/**
 * 汇总快照：总数、各类计数、最长批注条目快照。
 *
 * @property total 有效笔记总数（非法件不计）。
 * @property byKind 四类计数；空类计 0，键固定为四类全量。
 * @property longestNote 批注最长的一条快照；全无批注时为 null。
 */
data class GroupStats(
    val total: Int,
    val byKind: Map<NoteKind, Int>,
    val longestNote: LongestNote?,
) {

    /** 最长批注快照：只回传展示所需字段，不把整条可变引用漏给上层。 */
    data class LongestNote(
        val kind: NoteKind,
        val chapterIndex: Int,
        val excerpt: String,
        val note: String,
        val createdAt: Long,
    )

    companion object {

        /** 空快照：全零计数、无最长件。 */
        val Empty: GroupStats = GroupStats(
            total = 0,
            byKind = NoteKind.ORDERED.associateWith { 0 },
            longestNote = null,
        )

        /**
         * 汇总一批笔记。最长件按批注去空白后的长度取首达者；
         * 长度并列时保留先入参的一条，不回扫入参次序。
         */
        fun summarize(entries: List<NoteEntry>): GroupStats {
            val valid = entries.filter { it.valid }
            val counts = NoteKind.ORDERED.associateWith { kind ->
                valid.count { it.kind == kind }
            }
            val longest = valid.filter { it.hasNote }
                .maxByOrNull { it.trimmedNote!!.length }
                ?.let {
                    LongestNote(
                        kind = it.kind,
                        chapterIndex = it.span.chapterIndex,
                        excerpt = it.span.excerpt,
                        note = it.trimmedNote!!,
                        createdAt = it.createdAt,
                    )
                }
            return GroupStats(total = valid.size, byKind = counts, longestNote = longest)
        }
    }
}
