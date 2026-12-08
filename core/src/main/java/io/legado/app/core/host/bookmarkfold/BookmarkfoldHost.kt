package io.legado.app.core.host.bookmarkfold

/**
 * 书签折叠状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单主题：书签折叠）：
 * - 默认阈值 [DEFAULT_THRESHOLD]；同一章内，与组锚点（最早偏移）偏移差严格小于阈值的
 *   书签并入同组，阈值边界（差值 == 阈值）不折叠；
 * - 跨章书签永不并组；每组保留最早偏移作为代表偏移，备注随代表书签；
 * - 非法记录（id 空白 / 章节下标负 / 偏移负）丢弃并记 invalidCount，不参与分组；
 * - 排序按 (chapterIndex, anchorOffset, 首个成员 id) 升序，保证确定性；
 * - 四态：Ready / Degraded（有书签被并入他组）/ Empty（零有效书签）/ Failed；Reset 清空并回默认阈值。
 */
class BookmarkfoldHost {

    /** 当前折叠快照（不可变，外部只读）。 */
    var state: FoldState = FoldState(emptyList(), DEFAULT_THRESHOLD)
        private set

    /** 宿主显式状态。 */
    var stage: FoldStage = FoldStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FoldVerdict = FoldVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookmarkfoldStats = BookmarkfoldStats.Empty
        private set

    /** 当前有效书签（未折叠前的归一化列表）。 */
    private var marks: List<FoldMark> = emptyList()

    /** 折叠阈值。 */
    private var threshold: Int = DEFAULT_THRESHOLD

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部书签，分组与阈值口径只此一处。 */
    fun dispatch(event: FoldEvent): FoldState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is FoldEvent.DataReady -> onDataReady(event.list)
            is FoldEvent.DataMissing -> onDataMissing(event.reason)
            FoldEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(raw: List<FoldMark>) {
        val valid = mutableListOf<FoldMark>()
        var invalid = 0
        for (mark in raw) {
            if (!isValid(mark)) {
                invalid += 1
                continue
            }
            valid.add(mark.copy(note = normalizeNote(mark.note)))
        }
        val groups = fold(valid)
        marks = valid
        stats = stats.copy(
            invalidCount = stats.invalidCount + invalid,
            foldedGroupCount = stats.foldedGroupCount + groups.count { it.memberCount >= 2 },
            absorbedCount = stats.absorbedCount + groups.sumOf { it.memberCount - 1 },
            groupCount = stats.groupCount + groups.size,
        )
        when {
            valid.isEmpty() -> {
                stage = FoldStage.Empty
                lastMark = if (invalid > 0) FoldVerdict.INVALID else FoldVerdict.PLAIN
            }
            groups.any { it.memberCount >= 2 } -> {
                stage = FoldStage.Degraded
                lastMark = FoldVerdict.FOLDED
            }
            else -> {
                stage = FoldStage.Ready
                lastMark = if (invalid > 0) FoldVerdict.INVALID else FoldVerdict.PLAIN
            }
        }
        reason = null
        publish(groups)
    }

    private fun onReset() {
        marks = emptyList()
        threshold = DEFAULT_THRESHOLD
        stage = FoldStage.Empty
        lastMark = FoldVerdict.PLAIN
        reason = null
        publish(emptyList())
    }

    private fun onDataMissing(reason: String) {
        marks = emptyList()
        threshold = DEFAULT_THRESHOLD
        stage = FoldStage.Failed
        this.reason = reason
        lastMark = FoldVerdict.INVALID
        publish(emptyList())
    }

    /** 合法性：id 非空白、章节下标非负、偏移非负。 */
    private fun isValid(mark: FoldMark): Boolean =
        mark.id.isNotBlank() && mark.chapterIndex >= 0 && mark.offset >= 0

    /** 备注归一：null 与空白串等价为无注。 */
    private fun normalizeNote(note: String?): String? {
        if (note == null) return null
        val trimmed = note.trim()
        return if (trimmed.isEmpty()) null else trimmed
    }

    /** 主分组流程：按章归堆，章内按偏移升序贪心并组。 */
    private fun fold(valid: List<FoldMark>): List<FoldGroup> {
        val byChapter = valid.groupBy { it.chapterIndex }
        val groups = mutableListOf<FoldGroup>()
        for ((chapter, chapterMarks) in byChapter) {
            val ordered = chapterMarks.sortedWith(compareBy({ it.offset }, { it.id }))
            var anchor: FoldMark? = null
            var members = mutableListOf<FoldMark>()
            for (mark in ordered) {
                val current = anchor
                if (current == null || mark.offset - current.offset >= threshold) {
                    if (current != null) {
                        groups.add(buildGroup(chapter, members))
                    }
                    members = mutableListOf()
                    anchor = mark
                }
                members.add(mark)
            }
            if (members.isNotEmpty()) {
                groups.add(buildGroup(chapter, members))
            }
        }
        return groups.sortedWith(compareBy({ it.chapterIndex }, { it.anchorOffset }, { it.memberIds.firstOrNull() ?: "" }))
    }

    /** 组构造：锚点为最早偏移成员，成员 id 字典序排列。 */
    private fun buildGroup(chapter: Int, members: List<FoldMark>): FoldGroup {
        val anchor = members.minByOrNull { it.offset } ?: error("empty group")
        val ids = members.map { it.id }.sorted()
        return FoldGroup(
            chapterIndex = chapter,
            anchorOffset = anchor.offset,
            memberCount = members.size,
            memberIds = ids,
            note = anchor.note,
        )
    }

    private fun publish(groups: List<FoldGroup>) {
        state = FoldState(groups = groups, threshold = threshold)
    }

    companion object {
        /** 默认折叠阈值：章内偏移差小于该值即并组。 */
        const val DEFAULT_THRESHOLD: Int = 120
    }
}
