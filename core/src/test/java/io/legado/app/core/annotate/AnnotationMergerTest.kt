package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationMergeState.ADJACENT_GAP_TOLERANCE
import io.legado.app.core.annotate.AnnotationMergeState.AnnotationNote
import io.legado.app.core.annotate.AnnotationMergeState.MergedAnnotationSegment
import io.legado.app.core.annotate.AnnotationMergeState.MergeState
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.CrossChapterDuplicate
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.DuplicateId
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.Merged
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.NonMergeable
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.Rejected
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.ReversedInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationMerger] 同章相邻批注区间合并单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同章首尾相接 / 重叠并入，间隙等于容差并入、超出容差另起，
 * 跨章不并，作者字典序去重，笔记按作者分组保序，起止倒序 / 跨章同标识 / 同章标识重复整批拒绝，
 * 合并条数回报，空输入封闭态，同输入幂等，定序不依赖输入原序或 hash 序；每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class AnnotationMergerTest {

    /** 夹具快捷构造批注；默认第 0 章、作者「砚秋」、笔记文本随标识可辨识。 */
    private fun note(
        id: String,
        chapter: Int = 0,
        start: Int,
        end: Int,
        author: String = "砚秋",
        note: String = "笔记-$id",
    ): AnnotationNote = AnnotationNote(
        id = id,
        chapterIndex = chapter,
        start = start,
        end = end,
        author = author,
        note = note,
    )

    /** 取结果段清单；拒绝态直接判红并带出原因。 */
    private fun segmentsOf(state: MergeState): List<MergedAnnotationSegment> = when (state) {
        is Merged -> state.segments
        is NonMergeable -> state.segments
        is Rejected -> error("应非拒绝态：${state.reason}")
    }

    /** 取已成段结果；非 Merged 态判红。 */
    private fun mergedOf(state: MergeState): Merged = when (state) {
        is Merged -> state
        else -> error("应为 Merged 态：$state")
    }

    /** 单条批注不成段：合法但无可并入，落 NonMergeable，段内保留该条。 */
    @Test
    fun `单条批注自成一段不成合并段`() {
        val state = AnnotationMerger.merge(listOf(note("a", start = 0, end = 10)))
        assertTrue(state is NonMergeable)
        val segments = segmentsOf(state)
        assertEquals(1, segments.size)
        assertEquals(1, segments.first().memberCount)
        assertEquals(listOf("a"), segments.first().sourceIds)
    }

    /** 两条首尾相接（前段止 == 后段起）并入同一段；改坏相邻判定会让它们被拆成两段而红。 */
    @Test
    fun `两条首尾相接批注合并为一段`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10),
                note("b", start = 10, end = 20),
            ),
        )
        val merged = mergedOf(state)
        assertEquals(1, merged.segments.size)
        assertEquals(1, merged.mergedCount)
        val segment = merged.segments.first()
        assertEquals(0, segment.start)
        assertEquals(20, segment.end)
        assertEquals(listOf("a", "b"), segment.sourceIds)
    }

    /** 两条重叠（后段起小于前段止）并入同一段；段终点取段内最大止下标。 */
    @Test
    fun `两条重叠批注合并为一段`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 15),
                note("b", start = 10, end = 20),
            ),
        )
        val segment = mergedOf(state).segments.first()
        assertEquals(0, segment.start)
        assertEquals(20, segment.end)
        assertEquals(2, segment.memberCount)
    }

    /** 间隙等于容差（ gap = 容差）并入同一段；容差边界判定改严会让此例红。 */
    @Test
    fun `间隙等于容差时合并`() {
        val gap = ADJACENT_GAP_TOLERANCE
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10),
                note("b", start = 10 + gap, end = 20 + gap),
            ),
        )
        assertEquals(1, mergedOf(state).segments.size)
    }

    /** 间隙超出容差 1 字符即另起一段；容差判定改松会让两段被错误折并而红。 */
    @Test
    fun `间隙超出容差时不合并`() {
        val gap = ADJACENT_GAP_TOLERANCE
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10),
                note("b", start = 11 + gap, end = 21 + gap),
            ),
        )
        assertTrue(state is NonMergeable)
        assertEquals(2, segmentsOf(state).size)
    }

    /** 三条链式首尾相接并入同一段；合并掉的条数 = 3 − 1 = 2。 */
    @Test
    fun `三条链式相邻批注合并为一段`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10),
                note("b", start = 10, end = 20),
                note("c", start = 20, end = 30),
            ),
        )
        val merged = mergedOf(state)
        assertEquals(1, merged.segments.size)
        assertEquals(2, merged.mergedCount)
        val segment = merged.segments.first()
        assertEquals(3, segment.memberCount)
        assertEquals(30, segment.end)
    }

    /** 跨章即使首尾相接也不合并；跨章折并会让本段断言的两段数变 1 而红。 */
    @Test
    fun `跨章批注不合并`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", chapter = 0, start = 0, end = 10),
                note("b", chapter = 1, start = 10, end = 20),
            ),
        )
        assertTrue(state is NonMergeable)
        val segments = segmentsOf(state)
        assertEquals(2, segments.size)
        assertEquals(0, segments[0].chapterIndex)
        assertEquals(1, segments[1].chapterIndex)
    }

    /** 段内同一位作者出现两次，作者集去重后只保留一条；不去重会让作者列表长度为 2 而红。 */
    @Test
    fun `段内作者去重`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10, author = "砚秋"),
                note("b", start = 10, end = 20, author = "砚秋"),
            ),
        )
        val authors = mergedOf(state).segments.first().authors
        assertEquals(listOf("砚秋"), authors)
    }

    /** 笔记文本按作者分组，组内保序；换作者各成一组，不跨作者混排。 */
    @Test
    fun `笔记按作者分组且保序`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10, author = "砚秋", note = "甲"),
                note("b", start = 10, end = 20, author = "墨卿", note = "丙"),
                note("c", start = 20, end = 30, author = "砚秋", note = "乙"),
            ),
        )
        val grouped = mergedOf(state).segments.first().notesByAuthor
        assertEquals(listOf("甲", "乙"), grouped["砚秋"])
        assertEquals(listOf("丙"), grouped["墨卿"])
    }

    /** 起止倒序（起 > 止）整批拒绝，落 ReversedInterval，并指认条目标识。 */
    @Test
    fun `起止倒序批注被拒绝`() {
        val state = AnnotationMerger.merge(
            listOf(note("a", start = 20, end = 10)),
        )
        assertTrue(state is ReversedInterval)
        val rejected = state as ReversedInterval
        assertEquals(listOf("a"), rejected.offendingIds)
        assertTrue(rejected.reason.contains("倒序"))
    }

    /** 同章标识重复整批拒绝，落 DuplicateId；不静默以后一条覆盖前一条。 */
    @Test
    fun `同章标识重复被拒绝`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("dup", start = 0, end = 10),
                note("dup", start = 10, end = 20),
            ),
        )
        assertTrue(state is DuplicateId)
        assertEquals(listOf("dup"), (state as DuplicateId).offendingIds)
    }

    /** 合并条数回报：两条并入一段、一条独立，段数 2、原始 3 条，合并掉 1 条。 */
    @Test
    fun `合并条数按原始条数减段数回报`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10),
                note("b", start = 10, end = 20),
                note("c", start = 100, end = 110),
            ),
        )
        val merged = mergedOf(state)
        assertEquals(2, merged.segments.size)
        assertEquals(1, merged.mergedCount)
    }

    /** 空输入落 NonMergeable 封闭态，段清单为空；不落 null、不抛异常。 */
    @Test
    fun `空输入无可合并段`() {
        val state = AnnotationMerger.merge(emptyList())
        assertTrue(state is NonMergeable)
        assertTrue(segmentsOf(state).isEmpty())
    }

    /** 幂等：同一输入两次调用，段清单、合并条数与事件流逐项相等。 */
    @Test
    fun `同输入两次调用结果一致幂等`() {
        val input = listOf(
            note("a", start = 0, end = 10),
            note("b", start = 10, end = 20),
            note("c", chapter = 1, start = 0, end = 8),
        )
        assertEquals(AnnotationMerger.merge(input), AnnotationMerger.merge(input))
    }

    /** 稳定序：输入逆序打乱后，输出段清单与按章节 / 起点有序输入逐项相等；不依赖输入原序。 */
    @Test
    fun `输出次序稳定不依赖输入原序`() {
        val ordered = listOf(
            note("a", chapter = 0, start = 0, end = 10),
            note("b", chapter = 0, start = 30, end = 40),
            note("c", chapter = 1, start = 0, end = 8),
        )
        val shuffled = listOf(ordered[2], ordered[0], ordered[1])
        assertEquals(segmentsOf(AnnotationMerger.merge(ordered)), segmentsOf(AnnotationMerger.merge(shuffled)))
    }

    /** 大样本抽样：200 条批注全部入段回溯，笔记条数不丢，段清单按章节与起点升序。 */
    @Test
    fun `大样本抽样条目不丢且次序升序`() {
        val input = (0 until 200).map { i ->
            val chapter = i % 4
            val base = (i / 4) * 12
            note(
                id = "n$i",
                chapter = chapter,
                start = base,
                end = base + 10,
                author = if (i % 2 == 0) "砚秋" else "墨卿",
                note = "笔记$i",
            )
        }
        val state = AnnotationMerger.merge(input)
        val segments = segmentsOf(state)
        assertEquals(200, segments.sumOf { it.memberCount })
        assertEquals(200, segments.sumOf { it.allNotes.size })
        val keys = segments.map { it.chapterIndex to it.start }
        assertEquals(keys, keys.sortedWith(compareBy({ it.first }, { it.second })))
    }

    /** 同一标识跨章出现整批拒绝，落 CrossChapterDuplicate；内核不猜归属章节。 */
    @Test
    fun `跨章同一标识被拒绝`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("dup", chapter = 0, start = 0, end = 10),
                note("dup", chapter = 1, start = 0, end = 10),
            ),
        )
        assertTrue(state is CrossChapterDuplicate)
        val rejected = state as CrossChapterDuplicate
        assertEquals(0, rejected.chapterA)
        assertEquals(1, rejected.chapterB)
    }

    /** 合并禁静默丢笔记：段内笔记展开条数等于成员条数，原文逐条在组内可回溯。 */
    @Test
    fun `合并段笔记逐条保留不静默丢弃`() {
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10, author = "砚秋", note = "原文一"),
                note("b", start = 10, end = 20, author = "墨卿", note = "原文二"),
                note("c", start = 20, end = 30, author = "砚秋", note = "原文三"),
            ),
        )
        val segment = mergedOf(state).segments.first()
        assertEquals(segment.memberCount, segment.allNotes.size)
        assertEquals(listOf("原文一", "原文三"), segment.notesByAuthor["砚秋"])
        assertEquals(listOf("原文二"), segment.notesByAuthor["墨卿"])
        assertFalse(segment.allNotes.isEmpty())
    }

    /** 负下标区间非法，落 ReversedInterval；负下标被当成合法区间会让此例红。 */
    @Test
    fun `负下标批注被拒绝`() {
        val state = AnnotationMerger.merge(
            listOf(note("a", start = -1, end = 10)),
        )
        assertTrue(state is ReversedInterval)
    }
}
