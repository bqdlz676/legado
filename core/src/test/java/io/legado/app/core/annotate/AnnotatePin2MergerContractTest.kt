package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationMergeState.AnnotationNote
import io.legado.app.core.annotate.AnnotationMergeState.MergeEvent
import io.legado.app.core.annotate.AnnotationMergeState.MergeState
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.DuplicateId
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.Merged
import io.legado.app.core.annotate.AnnotationMergeState.MergeState.NonMergeable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationMerger] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [AnnotationMerger] / [AnnotationMergeState] 既有公开入口
 * 未被既有 [AnnotationMergerTest] 钉死的决策分支逐条钉住；类名前缀 AnnotatePin2 与 WB203 的
 * AnnotatePin 系列区分。每条断言注释标注被 pin 的源码文件与行号；阈值沿用源码当前取值，源码常量
 * 无注释处注明「沿用既有实现，不新增口径」。
 *
 * 〔既有覆盖（WB203 前的普通单测，本件不重复）〕首尾相接 / 重叠并入、间隙等于与超出容差、跨章不并、
 * 作者去重、笔记按作者分组保序、起止倒序 / 负下标 / 同章重复 / 跨章重复拒绝、合并条数、空输入、
 * 幂等、稳定序、大样本不丢条目。
 *
 * 〔本件补钉〕负容差归零、空白标识占位回显、作者字典序、同区间按标识兜底定序、事件流成段留痕、
 * 跨章首尾相接仍分段、段内起止取极值、同输入幂等。
 */
class AnnotatePin2MergerContractTest {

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

    /** 取已成段结果；非 Merged 态判红。 */
    private fun mergedOf(state: MergeState): Merged = when (state) {
        is Merged -> state
        else -> error("应为 Merged 态：$state")
    }

    // ---- 边界值：容差负值归零 ----

    /** 负容差按 0 处理：间隙 1 字符在归零后超出容差，两条另起一段；容差闸改松会错误折并而红。 */
    @Test
    fun pin_negativeGapTolerance_coercedToZero() {
        // AnnotationMerger.kt:36 gapTolerance.coerceAtLeast(0)，负值容差按 0 处理
        // AnnotationMerger.kt:78 并入条件 note.start <= segmentEnd(buffer) + tolerance
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10),
                note("b", start = 11, end = 20),
            ),
            gapTolerance = -5,
        )
        assertTrue(state is NonMergeable)
        assertEquals(2, (state as NonMergeable).segments.size)
    }

    // ---- 拒绝分支：空白标识 ----

    /** 标识空白整批拒绝，拒绝清单以占位符〈空白标识〉回显；空白被当合法标识放行会让类型断言红。 */
    @Test
    fun pin_blankIdentity_rejectedPlaceholderId() {
        // AnnotationMerger.kt:123-129 id.isBlank() 为首项标识闸，落 DuplicateId
        // AnnotationMerger.kt:127 占位符「〈空白标识〉」回显无标识脏条目
        val state = AnnotationMerger.merge(listOf(note(id = "   ", start = 0, end = 10)))
        val rejected = state as DuplicateId
        assertEquals(listOf("〈空白标识〉"), rejected.offendingIds)
        assertTrue(rejected.reason.contains("空白"))
    }

    // ---- 段内归集：作者字典序 ----

    /** 段内作者按字典序升序去重：入段作者逆序输入，输出作者集仍按字典序排定。 */
    @Test
    fun pin_authorsSortedDictionaryOrder() {
        // AnnotationMerger.kt:168 authors = distinct().sorted()，字典序升序去重
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10, author = "b"),
                note("b", start = 10, end = 20, author = "a"),
            ),
        )
        assertEquals(listOf("a", "b"), mergedOf(state).segments.first().authors)
    }

    // ---- 确定序：同区间按标识兜底 ----

    /** 同章同起止的两条按标识字典序兜底定序；退到入参序或 hash 序会让 sourceIds 次序断言红。 */
    @Test
    fun pin_tieBreakByIdAscending() {
        // AnnotationMerger.kt:48-50 定序键 chapterIndex → start → end → id 升序稳定排序
        val state = AnnotationMerger.merge(
            listOf(
                note("b", start = 0, end = 10),
                note("a", start = 0, end = 10),
            ),
        )
        assertEquals(listOf("a", "b"), mergedOf(state).segments.first().sourceIds)
    }

    // ---- 事件流：成段过程留痕 ----

    /** 两条相邻并入一段：事件流依次为批次提供 → 开段 → 并入 → 段收尾，收尾条数与成员标识留痕。 */
    @Test
    fun pin_eventStreamRecordsOpenExtendClose() {
        // AnnotationMerger.kt:53 首事件 BatchProvided(notes.size)
        // AnnotationMerger.kt:71 首条开段 SegmentOpened
        // AnnotationMerger.kt:80 并入既有段 SegmentExtended(被并入, 段内首条)
        // AnnotationMerger.kt:59-63 段收尾 SegmentClosed(sourceIds, memberCount)
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 0, end = 10),
                note("b", start = 10, end = 20),
            ),
        )
        val events = mergedOf(state).events
        assertEquals(4, events.size)
        assertEquals(2, (events[0] as MergeEvent.BatchProvided).noteCount)
        assertTrue(events[1] is MergeEvent.SegmentOpened)
        val extended = events[2] as MergeEvent.SegmentExtended
        assertEquals("b", extended.sourceId)
        assertEquals("a", extended.intoSourceId)
        val closed = events[3] as MergeEvent.SegmentClosed
        assertEquals(2, closed.memberCount)
        assertEquals(listOf("a", "b"), closed.sourceIds)
    }

    // ---- 跨章口径：首尾相接也不跨章 ----

    /** 跨章即使区间首尾相接也各自成段；跨章折并会让段数变 1、章节归属断言红。 */
    @Test
    fun pin_crossChapterAdjacentStillSeparate() {
        // AnnotationMerger.kt:73-77 chapterIndex 不同先 flushBuffer 再开新段，绝不跨章合并
        val state = AnnotationMerger.merge(
            listOf(
                note("a", chapter = 0, start = 0, end = 10),
                note("b", chapter = 1, start = 10, end = 20),
            ),
        )
        val segments = (state as NonMergeable).segments
        assertEquals(2, segments.size)
        assertEquals(0, segments[0].chapterIndex)
        assertEquals(1, segments[1].chapterIndex)
    }

    // ---- 段内极值：起点最小、终点最大 ----

    /** 重叠并入后段起点取段内最小起下标、终点取段内最大止下标；极值取反会让起止断言红。 */
    @Test
    fun pin_segmentExtremesMinStartMaxEnd() {
        // AnnotationMerger.kt:166 start = buffer.minOf { it.start }
        // AnnotationMerger.kt:167 end = buffer.maxOf { it.end }
        val state = AnnotationMerger.merge(
            listOf(
                note("a", start = 5, end = 15),
                note("b", start = 0, end = 10),
            ),
        )
        val segment = mergedOf(state).segments.first()
        assertEquals(0, segment.start)
        assertEquals(15, segment.end)
    }

    // ---- 幂等 ----

    /** 同输入两次合并结果逐字段一致；合并器纯函数，不依赖输入原序或内部可变状态。 */
    @Test
    fun pin_idempotentSameInputEqualFullState() {
        // AnnotationMerger.kt:21-22 同输入两次调用结果一致，不依赖输入原序或 hash 序
        val input = listOf(
            note("a", chapter = 0, start = 0, end = 10),
            note("b", chapter = 0, start = 10, end = 20),
            note("c", chapter = 1, start = 0, end = 8),
        )
        assertEquals(AnnotationMerger.merge(input), AnnotationMerger.merge(input))
    }
}
