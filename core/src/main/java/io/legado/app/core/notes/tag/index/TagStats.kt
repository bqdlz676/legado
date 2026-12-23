package io.legado.app.core.notes.tag.index

import io.legado.app.core.notes.tag.model.TagSet

/**
 * 标签统计快照：标签总数 / 覆盖笔记数 / 单笔记标签数最值与均值。
 *
 * @property tagTotal 去重后的标签总数（按归并键）。
 * @property coveredNotes 至少带一个标签的笔记数。
 * @property minTagsPerNote 单笔记标签数最小值；无覆盖笔记时为 0。
 * @property maxTagsPerNote 单笔记标签数最大值；无覆盖笔记时为 0。
 * @property averagePerNote 单笔记平均标签数；无覆盖笔记时为 0.0，不除零。
 */
data class TagStats(
    val tagTotal: Int,
    val coveredNotes: Int,
    val minTagsPerNote: Int,
    val maxTagsPerNote: Int,
    val averagePerNote: Double,
) {

    /** 是否没有任何带标签的笔记。 */
    val isEmpty: Boolean get() = coveredNotes == 0

    companion object {

        /** 空快照：全零计数、均值 0.0，兜底不除零。 */
        val Empty: TagStats = TagStats(0, 0, 0, 0, 0.0)

        /**
         * 汇总一批 `笔记键 → 标签集合`。
         *
         * 标签总数按归并键跨笔记去重；覆盖笔记只计非空集合；均值按标签出现次数
         * 除以覆盖笔记数，覆盖为 0 时回落 [Empty]，不做零除。
         */
        fun summarize(records: List<Pair<String, TagSet>>): TagStats {
            val covered = records.filter { it.second.tags.isNotEmpty() }
            if (covered.isEmpty()) return Empty

            val distinctTags = covered.flatMap { it.second.tags.map { tag -> tag.mergeKey } }
                .toSet()
            val perNoteCounts = covered.map { it.second.tags.size }
            val occurrences = perNoteCounts.sum()

            return TagStats(
                tagTotal = distinctTags.size,
                coveredNotes = covered.size,
                minTagsPerNote = perNoteCounts.minOrNull() ?: 0,
                maxTagsPerNote = perNoteCounts.maxOrNull() ?: 0,
                averagePerNote = occurrences.toDouble() / covered.size,
            )
        }
    }
}
