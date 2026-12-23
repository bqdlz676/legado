package io.legado.app.core.notes.group

import io.legado.app.core.notes.model.NoteEntry

/**
 * 按章汇总的一组笔记：组内按字符位置升序，同位置再按创建时刻兜底。
 *
 * @property chapterIndex 章序（0 起）。
 * @property entries 组内有效笔记；空组不出现在汇总结果里。
 */
data class NoteGroup(
    val chapterIndex: Int,
    val entries: List<NoteEntry>,
) {

    val entryCount: Int get() = entries.size

    val annotatedCount: Int get() = entries.count { it.hasNote }

    companion object {

        /**
         * 按章汇总：有效件入组，非法件剔除、不入任何组；章序升序，
         * 组内按 `起点 → 终点 → 时刻` 稳定升序。没有有效件的章不产出空组。
         */
        fun byChapter(entries: List<NoteEntry>): List<NoteGroup> {
            val valid = entries.filter { it.valid }
            return valid.groupBy { it.span.chapterIndex }
                .toSortedMap()
                .map { (chapter, list) ->
                    val sorted = list.sortedWith(
                        compareBy(
                            { it.span.charStart },
                            { it.span.charEnd },
                            { it.createdAt },
                        )
                    )
                    NoteGroup(chapter, sorted)
                }
        }
    }
}
