package io.legado.app.core.bookmark.batch.move

/**
 * 冲突合并器：目标章已有同类书签时保首条，后到者合并留痕。
 *
 * 为什么独立成件：判重键是「书 + 目标章」，保首条规则只占槽位与冲突记录，
 * 不碰位移算术；分件后可单独断言「基线原位书签优先、先到位移书签优先、冲突留痕」。
 */
internal object MoveMerger {

    /** 候选位移条目：待合并的书签与其位移结果。 */
    internal data class Candidate(
        val bookmark: MoveBookmark,
        val shifted: MoveShifter.Shifted,
    )

    /**
     * 占用槽位判重：基线（未选中）书签原位保留，先到的位移书签占槽；后到者冲突出局。
     *
     * @param bookmarks 全量快照；基线 = 不在选中集合内的书签。
     * @param selectedIds 本次选中的 id 集合（用于剔除基线中的自选项）。
     * @param candidates 待合并的位移候选（按选择先后排序）。
     */
    fun merge(
        bookmarks: List<MoveBookmark>,
        selectedIds: Set<String>,
        candidates: List<Candidate>,
    ): Planned {
        // 基线占位：未被选中的书签留在原章，它们天然优先于任何后到位移。
        val occupied = linkedMapOf<String, String>()
        bookmarks.forEach { b ->
            if (b.id !in selectedIds) occupied[slotKey(b.bookId, b.chapterIndex)] = b.id
        }

        val relocated = mutableListOf<RelocatedEntry>()
        val conflicts = mutableListOf<MergeConflict>()

        candidates.forEach { candidate ->
            val b = candidate.bookmark
            val key = slotKey(b.bookId, candidate.shifted.toChapter)
            val keptId = occupied[key]
            if (keptId != null) {
                // 槽位已占：保首条，本条不进 relocated，只记冲突留痕可回源。
                conflicts += MergeConflict(
                    id = b.id,
                    bookId = b.bookId,
                    targetChapter = candidate.shifted.toChapter,
                    keptId = keptId,
                    detail = "目标章 ${candidate.shifted.toChapter} 已有同类书签 $keptId，合并保首条，本条并入。",
                )
            } else {
                occupied[key] = b.id
                relocated += RelocatedEntry(
                    id = b.id,
                    bookId = b.bookId,
                    fromChapter = candidate.shifted.fromChapter,
                    toChapter = candidate.shifted.toChapter,
                    color = b.color,
                    clamped = candidate.shifted.clamped,
                )
            }
        }

        val conflictsSorted = conflicts.sortedWith(
            compareBy({ it.bookId }, { it.targetChapter }, { it.id }),
        )
        return Planned(
            relocated = relocated.sortedBy { it.id },
            conflicts = conflictsSorted,
            mergedCount = conflictsSorted.size,
        )
    }

    /** 槽位键：同书同章才算同类冲突；跨书同章互不影响。 */
    private fun slotKey(bookId: String, chapter: Int): String = "$bookId·$chapter"

    /** 合并中间产物：位移明细、冲突清单、合并计数；不对外暴露。 */
    internal data class Planned(
        val relocated: List<RelocatedEntry>,
        val conflicts: List<MergeConflict>,
        val mergedCount: Int,
    )
}
