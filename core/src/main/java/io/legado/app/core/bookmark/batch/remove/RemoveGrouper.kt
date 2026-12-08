package io.legado.app.core.bookmark.batch.remove

import io.legado.app.core.text.order.LabelOrder

/**
 * 批量删除分组：把有效删除项按所属书归组，输出稳定排序的分组清单。
 *
 * 为什么独立成件：跨书混选的归组规则只依赖 bookId 与排序，不碰准入口径；
 * 分组件可单独断言「同书同组、组间按 bookId 升序、组内按章节升序」。
 */
internal object RemoveGrouper {

    /** 跳过清单稳定排序：原因权重 → id；不随选择序裸排。 */
    private val SKIP_ORDER: Comparator<RemoveSkipped> = compareBy(
        { it.reason.rank },
        { it.id },
    )

    /**
     * 归组并装配分组清单。
     *
     * @param validation 准入归类结果。
     * @return 分组清单与排序后的跳过清单；分组内条目按章节序号 → id 排序。
     */
    fun group(validation: RemoveValidator.Validation): Planned {
        val groups = validation.valid
            .groupBy { it.bookId }
            .map { (bookId, hits) ->
                val entries = hits
                    .map { RemovedEntry(it.id, it.bookId, it.chapterIndex, it.color) }
                    .sortedWith(compareBy({ it.chapterIndex }, { it.id }))
                RemoveGroup(bookId = bookId, entries = entries)
            }
            .sortedWith { a, b -> LabelOrder.compare(a.bookId, b.bookId) }
        val skipped = validation.skipped.sortedWith(SKIP_ORDER)
        return Planned(groups = groups, skipped = skipped)
    }

    /** 规划中间产物：分组清单、跳过清单；不对外暴露。 */
    internal data class Planned(
        val groups: List<RemoveGroup>,
        val skipped: List<RemoveSkipped>,
    )
}
