package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationMergeState.ADJACENT_GAP_TOLERANCE
import io.legado.app.core.annotate.AnnotationMergeState.AnnotationNote
import io.legado.app.core.annotate.AnnotationMergeState.MergedAnnotationSegment
import io.legado.app.core.annotate.AnnotationMergeState.MergeEvent
import io.legado.app.core.annotate.AnnotationMergeState.MergeState

/**
 * 同章相邻批注区间合并器：把同章内首尾相接 / 重叠的批注折成合并段，跨章各自成段的纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；状态模型与三态定义见
 * [AnnotationMergeState]。本件只做区间相邻判定、段内作者归集与笔记保序，列表展示分组归
 * [AnnotationListGrouper]，导出去重归 [AnnotationExport]，回复线程折叠归 [AnnotationThread]。
 *
 * 〔合并口径〕
 * - 可并入：同章且下一条起下标 ≤ 当前段止下标 + [gapTolerance]；重叠区间同样满足。
 * - 跨章：章节下标不同一律另起一段，即使区间首尾相接也不跨章合并。
 * - 段内作者按字典序去重；笔记文本按作者分组、按入段先后保序；原始标识逐条留在段内，
 *   合并不静默丢笔记、不删改单条原文。
 * - 定序：先按章节下标、再按起下标、止下标、标识字典序升序，稳定排序；同输入两次调用结果一致，
 *   不依赖输入原序或 hash 序。
 */
object AnnotationMerger {

    /**
     * 合并入口：区间口径闸 → 标识重复闸 → 确定性定序 → 同章贪心成段 → 段内归集 → 三态出结果。
     *
     * @param notes 待合并批注列表（顺序任意，入口内按确定性键重排；不就地改动）
     * @param gapTolerance 相邻间隙容差（字符）；默认 [ADJACENT_GAP_TOLERANCE]，负值按 0 处理
     */
    fun merge(
        notes: List<AnnotationNote>,
        gapTolerance: Int = ADJACENT_GAP_TOLERANCE,
    ): MergeState {
        val tolerance = gapTolerance.coerceAtLeast(0)

        validateInterval(notes)?.let { return it }
        validateIdentity(notes)?.let { return it }

        if (notes.isEmpty()) {
            return MergeState.NonMergeable(
                segments = emptyList(),
                reason = "无批注输入，无可合并段",
            )
        }

        val ordered = notes.sortedWith(
            compareBy({ it.chapterIndex }, { it.start }, { it.end }, { it.id }),
        )

        val segments = mutableListOf<MergedAnnotationSegment>()
        val events = mutableListOf<MergeEvent>(MergeEvent.BatchProvided(notes.size))
        val buffer = mutableListOf<AnnotationNote>()

        fun flushBuffer() {
            if (buffer.isEmpty()) return
            segments += buildSegment(buffer)
            events += MergeEvent.SegmentClosed(
                sourceIds = buffer.map { it.id },
                memberCount = buffer.size,
            )
            buffer.clear()
        }

        for (note in ordered) {
            val last = buffer.lastOrNull()
            when {
                last == null -> {
                    buffer += note
                    events += MergeEvent.SegmentOpened(note.id, note.chapterIndex)
                }
                last.chapterIndex != note.chapterIndex -> {
                    flushBuffer()
                    buffer += note
                    events += MergeEvent.SegmentOpened(note.id, note.chapterIndex)
                }
                note.start <= segmentEnd(buffer) + tolerance -> {
                    buffer += note
                    events += MergeEvent.SegmentExtended(note.id, buffer.first().id)
                }
                else -> {
                    flushBuffer()
                    buffer += note
                    events += MergeEvent.SegmentOpened(note.id, note.chapterIndex)
                }
            }
        }
        flushBuffer()

        return if (segments.size == notes.size) {
            MergeState.NonMergeable(
                segments = segments,
                reason = "相邻批注均超出容差或分属不同章，无可并入段",
            )
        } else {
            MergeState.Merged(
                segments = segments,
                mergedCount = notes.size - segments.size,
                events = events,
            )
        }
    }

    /** 区间口径闸：起下标大于止下标，或任一下标为负，整批拒绝；首条非法条目留痕在原因串。 */
    private fun validateInterval(notes: List<AnnotationNote>): MergeState.Rejected? {
        val bad = notes.firstOrNull { it.start > it.end || it.start < 0 || it.end < 0 }
        return bad?.let {
            MergeState.ReversedInterval(
                reason = "批注「${it.id}」区间非法：起 ${it.start} / 止 ${it.end}，" +
                    "起止倒序或下标为负，无法判定相邻关系",
                offendingIds = listOf(it.id),
                start = it.start,
                end = it.end,
            )
        }
    }

    /**
     * 标识闸：标识空白、同章重复、跨章重复分别落对应拒绝分支；先按标识归集，再按出现章节判定。
     */
    private fun validateIdentity(notes: List<AnnotationNote>): MergeState.Rejected? {
        val blank = notes.firstOrNull { it.id.isBlank() }
        if (blank != null) {
            return MergeState.DuplicateId(
                reason = "批注标识空白，无法指认条目，整批拒绝",
                offendingIds = listOf("〈空白标识〉"),
            )
        }

        val byId = notes.groupBy { it.id }
        for ((id, group) in byId) {
            if (group.size <= 1) continue
            val chapters = group.map { it.chapterIndex }.distinct()
            if (chapters.size > 1) {
                return MergeState.CrossChapterDuplicate(
                    reason = "标识「$id」同时出现在第 ${chapters[0]} 章与第 ${chapters[1]} 章，" +
                        "无法判定是否同一条批注",
                    offendingIds = listOf(id),
                    chapterA = chapters[0],
                    chapterB = chapters[1],
                )
            }
            return MergeState.DuplicateId(
                reason = "标识「$id」在同章重复 ${group.size} 次，无法确定先后次序",
                offendingIds = listOf(id),
            )
        }
        return null
    }

    /** 当前缓冲段的止下标 = 段内最大止下标；重叠并入后段终点随之后延。 */
    private fun segmentEnd(buffer: List<AnnotationNote>): Int = buffer.maxOf { it.end }

    /**
     * 段内归集：章节与起止取段内极值；作者字典序去重；笔记按作者分组保序，作者键按首次出现
     * 次序入 LinkedHashMap，不依赖 hash 序；原始标识逐条保留。
     */
    private fun buildSegment(buffer: List<AnnotationNote>): MergedAnnotationSegment {
        val notesByAuthor = LinkedHashMap<String, MutableList<String>>()
        for (member in buffer) {
            notesByAuthor.getOrPut(member.author) { mutableListOf() } += member.note
        }
        return MergedAnnotationSegment(
            chapterIndex = buffer.first().chapterIndex,
            start = buffer.minOf { it.start },
            end = buffer.maxOf { it.end },
            authors = buffer.map { it.author }.distinct().sorted(),
            notesByAuthor = notesByAuthor.mapValues { (_, values) -> values.toList() },
            sourceIds = buffer.map { it.id },
        )
    }
}
