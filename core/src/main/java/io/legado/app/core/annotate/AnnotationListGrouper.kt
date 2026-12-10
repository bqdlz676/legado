package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationListState.AnnotationEntry
import io.legado.app.core.annotate.AnnotationListState.AnnotationGroup
import io.legado.app.core.annotate.AnnotationListState.DEFAULT_SORT_KEY_CODE
import io.legado.app.core.annotate.AnnotationListState.EntrySortKey
import io.legado.app.core.annotate.AnnotationListState.GroupKey
import io.legado.app.core.annotate.AnnotationListState.ListState
import io.legado.app.core.annotate.AnnotationListState.MAX_ENTRY_COUNT

/**
 * 批注列表分组器：给定一批条目，按分组键建组、组内稳定排序、组间定序、空组过滤计数、
 * 超上限截断标注的纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；状态模型与五态定义见
 * [AnnotationListState]。本件只做分组、排序与计数，回复线程归 [AnnotationThread]，
 * 语义聚类归 [BookmarkCluster]，可见性屏蔽归 [AnnotationVisibilityFilter]，交互回显归接线层。
 *
 * 〔分组与排序口径〕
 * - 组内：按 [EntrySortKey] 排，平局按标识字典序兜底；同时间不再依赖输入原序或 hash 序。
 * - 组间：按章节下标升序（章节组）或作者字典序（作者组），平局按组内首条标识兜底；
 *   不分组时全部条目进单一线性组。
 * - 空组：花名册中无成员的组不进展示清单，被过滤组数单独回报；无花名册时分组结果天然无空组。
 * - 截断：条目数超 [MAX_ENTRY_COUNT] 时按入参原序保留前 N 条，其余计入 droppedCount 并标
 *   capped；截断不整批拒绝，也不静默丢条目。
 * - 幂等：同一输入（条目、分组键、排序键、花名册）两次调用结果分组与次序一致；同键同序稳定。
 */
object AnnotationListGrouper {

    /**
     * 分组入口：排序键闸 → 空输入闸 → 条目字段闸 → 上限截断 → 建组 → 组内排序 → 组间定序
     * → 空组过滤计数。
     *
     * @param entries 待分组条目列表（顺序任意，入口内按确定性键重排；不就地改动）
     * @param groupKey 分组键：按章节 / 按作者 / 不分组
     * @param expectedChapters 章节花名册（仅 [GroupKey.ByChapter] 生效）；花名册中无成员的
     *   章节作为空组被过滤并计数，null 表示不提供花名册
     * @param expectedAuthors 作者花名册（仅 [GroupKey.ByAuthor] 生效）；口径同章节花名册
     * @param sortKeyCode 组内排序键识别码；未登记落 [ListState.RejectedInvalidSortKey]，
     *   默认 [AnnotationListState.DEFAULT_SORT_KEY_CODE]
     */
    fun group(
        entries: List<AnnotationEntry>,
        groupKey: GroupKey,
        expectedChapters: List<Int>? = null,
        expectedAuthors: List<String>? = null,
        sortKeyCode: String = DEFAULT_SORT_KEY_CODE,
    ): ListState {
        val sortKey = EntrySortKey.fromCode(sortKeyCode) ?: return ListState.RejectedInvalidSortKey(
            reason = "排序键识别码「$sortKeyCode」未登记；已知码：" +
                EntrySortKey.values().joinToString(" / ") { it.code },
            offendingCode = sortKeyCode,
        )

        if (entries.isEmpty()) {
            return ListState.Empty
        }

        val invalid = entries.filter { !isValid(it) }
        if (invalid.isNotEmpty()) {
            return ListState.RejectedInvalidEntry(
                reason = buildInvalidReason(invalid),
                offendingIds = invalid.map { displayId(it) },
            )
        }

        val capped: Boolean
        val droppedCount: Int
        val kept = if (entries.size > MAX_ENTRY_COUNT) {
            capped = true
            droppedCount = entries.size - MAX_ENTRY_COUNT
            entries.take(MAX_ENTRY_COUNT)
        } else {
            capped = false
            droppedCount = 0
            entries
        }

        val groups = buildGroups(kept, groupKey, sortKey)
        val emptyGroupCount = countEmptyGroups(kept, groupKey, expectedChapters, expectedAuthors)
        val totalCount = groups.sumOf { it.memberCount }

        return if (emptyGroupCount > 0) {
            ListState.EmptyGroupsFiltered(
                groups = groups,
                filteredEmptyGroupCount = emptyGroupCount,
                groupCount = groups.size,
                totalCount = totalCount,
                capped = capped,
                droppedCount = droppedCount,
            )
        } else {
            ListState.Grouped(
                groups = groups,
                groupCount = groups.size,
                totalCount = totalCount,
                capped = capped,
                droppedCount = droppedCount,
            )
        }
    }

    /**
     * 条目字段闸：标识非空白、章节下标非负、作者非空白、创建时间为正；任一不满足即脏数据。
     * 档位在模型层已固定为登记枚举，不存在未登记档位分支。
     */
    private fun isValid(entry: AnnotationEntry): Boolean =
        entry.id.isNotBlank() &&
            entry.chapterIndex >= 0 &&
            entry.author.isNotBlank() &&
            entry.createdAt > 0

    /** 非法原因：逐条点出缺失 / 越界字段，末尾汇总脏条目标识，便于上层回显核对。 */
    private fun buildInvalidReason(invalid: List<AnnotationEntry>): String {
        val details = invalid.joinToString("；") { entry ->
            val reasons = mutableListOf<String>()
            if (entry.id.isBlank()) reasons += "标识空白"
            if (entry.chapterIndex < 0) reasons += "章节下标 ${entry.chapterIndex} 为负"
            if (entry.author.isBlank()) reasons += "作者空白"
            if (entry.createdAt <= 0) reasons += "创建时间 ${entry.createdAt} 非正"
            "${displayId(entry)}：${reasons.joinToString("、")}"
        }
        return "条目字段缺失或越界，整批拒绝：$details"
    }

    /** 条目标识回显：空白标识取占位符，保证拒绝清单里每条脏数据都有可指认的位置。 */
    private fun displayId(entry: AnnotationEntry): String =
        entry.id.ifBlank { "〈空白标识〉" }

    /**
     * 建组：按分组键把保留条目切成组，成员按组内次序排定，组清单按组间次序排定；
     * 不分组时产出单一线性组。分组键相同的条目必然落进同一组，不做名字相似归并。
     */
    private fun buildGroups(
        kept: List<AnnotationEntry>,
        groupKey: GroupKey,
        sortKey: EntrySortKey,
    ): List<AnnotationGroup> {
        val orderedMembers: (List<AnnotationEntry>) -> List<AnnotationEntry> = { members ->
            members.sortedWith(memberOrder(sortKey))
        }
        return when (groupKey) {
            GroupKey.ByChapter -> kept.groupBy { it.chapterIndex }
                .map { (chapter, members) ->
                    AnnotationGroup(
                        key = GroupKey.ByChapter,
                        label = "章节 $chapter",
                        chapterIndex = chapter,
                        author = null,
                        members = orderedMembers(members),
                    )
                }
                .sortedWith(chapterGroupOrder)

            GroupKey.ByAuthor -> kept.groupBy { it.author }
                .map { (author, members) ->
                    AnnotationGroup(
                        key = GroupKey.ByAuthor,
                        label = author,
                        chapterIndex = null,
                        author = author,
                        members = orderedMembers(members),
                    )
                }
                .sortedWith(authorGroupOrder)

            GroupKey.None -> listOf(
                AnnotationGroup(
                    key = GroupKey.None,
                    label = "全部批注",
                    chapterIndex = null,
                    author = null,
                    members = orderedMembers(kept),
                ),
            )
        }
    }

    /**
     * 空组计数：花名册中存在、但保留条目里无成员的键计为一个被过滤空组；
     * 花名册去重后比对，重复花名册项不重复计数；不分组不做空组计数。
     */
    private fun countEmptyGroups(
        kept: List<AnnotationEntry>,
        groupKey: GroupKey,
        expectedChapters: List<Int>?,
        expectedAuthors: List<String>?,
    ): Int = when (groupKey) {
        GroupKey.ByChapter -> expectedChapters
            ?.distinct()
            ?.count { chapter -> kept.none { it.chapterIndex == chapter } }
            ?: 0

        GroupKey.ByAuthor -> expectedAuthors
            ?.distinct()
            ?.count { author -> kept.none { it.author == author } }
            ?: 0

        GroupKey.None -> 0
    }

    /** 组内次序：时间升序 / 标识字典序，按排序键择一；平局由第二个键兜底，保证稳定。 */
    private fun memberOrder(sortKey: EntrySortKey): Comparator<AnnotationEntry> = when (sortKey) {
        EntrySortKey.TimeAsc -> compareBy({ it.createdAt }, { it.id })
        EntrySortKey.IdAsc -> compareBy({ it.id }, { it.createdAt })
    }

    /** 章节组间次序：章节下标升序，平局按组内首条标识字典序兜底；不依赖 hash 序。 */
    private val chapterGroupOrder: Comparator<AnnotationGroup> = compareBy(
        { it.chapterIndex ?: Int.MAX_VALUE },
        { it.members.firstOrNull()?.id ?: "" },
    )

    /** 作者组间次序：作者字典序升序，平局按组内首条标识字典序兜底；不依赖 hash 序。 */
    private val authorGroupOrder: Comparator<AnnotationGroup> = compareBy(
        { it.author ?: "" },
        { it.members.firstOrNull()?.id ?: "" },
    )
}
