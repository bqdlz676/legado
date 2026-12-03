package io.legado.app.core.text.layout.footnote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页脚注排布、回推与统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑩：单注进脚、注号顺序、尾部 spill、注文不截断、separator 占高、
 * 单注超页高标 oversize、回推行数、回推残余、无注空脚不留线、统计一致；
 * 附 spill 保序、度量兜底。夹具脚区高 200、注文行高 20、分隔高 10，容量 9 行。
 */
class FootnotePlannerTest {

    private val area = FootArea(maxHeight = 200f, lineHeight = 20f, separatorHeight = 10f)

    private fun ref(ordinal: Int, id: String, text: String = "注文-$id", mark: String = "①") =
        NoteRef(anchorOrdinal = ordinal, mark = mark, noteId = id, noteText = text)

    private fun metrics(rows: Map<String, Int>, fallback: Int = 1): NoteMetrics =
        NoteMetrics.of(rows, fallback)

    @Test
    fun `① 单注进脚落位并占对应行数`() {
        val plan = FootnotePlanner.plan(
            listOf(ref(0, "n1", "第一条注文")),
            area,
            metrics(mapOf("n1" to 2)),
        )

        assertEquals(1, plan.placed.size)
        assertTrue(plan.spill.isEmpty())
        assertTrue(plan.separatorUsed)
        assertEquals(2, plan.occupiedRows)
        assertEquals("n1", plan.placed[0].ref.noteId)
    }

    @Test
    fun `② 注按正文注号顺序进脚与顺延`() {
        val refs = listOf(ref(2, "c"), ref(0, "a"), ref(1, "b"))

        val plan = FootnotePlanner.plan(refs, area, metrics(mapOf("a" to 1, "b" to 1, "c" to 1)))

        assertEquals(listOf("a", "b", "c"), plan.placed.map { it.ref.noteId })
    }

    @Test
    fun `③ 超容量尾部注整段 spill 到下一页`() {
        // 容量 9 行；4+4=8 放得下，第三条 4 行放不下，与后续一并顺延。
        val refs = listOf(ref(0, "a"), ref(1, "b"), ref(2, "c"))

        val plan = FootnotePlanner.plan(refs, area, metrics(mapOf("a" to 4, "b" to 4, "c" to 4)))

        assertEquals(listOf("a", "b"), plan.placed.map { it.ref.noteId })
        assertEquals(listOf("c"), plan.spill.map { it.noteId })
    }

    @Test
    fun `④ 落位与顺延注的注文都不截断`() {
        val fullText = "长注文：训诂名物地理音注异文，一字未删原样保留。"
        val refs = listOf(ref(0, "a", fullText), ref(1, "b", "另一条注文"))

        val plan = FootnotePlanner.plan(refs, area, metrics(mapOf("a" to 9, "b" to 4)))

        assertEquals(fullText, plan.placed[0].ref.noteText)
        assertEquals("另一条注文", plan.spill[0].noteText)
        assertEquals(fullText.length, plan.placed[0].ref.noteText.length)
    }

    @Test
    fun `⑤ separator 必占高度且有注才留线`() {
        assertEquals(9, area.capacityOf())
        val noSep = FootArea(maxHeight = 200f, lineHeight = 20f, separatorHeight = 0f)
        assertEquals(10, noSep.capacityOf())

        val plan = FootnotePlanner.plan(listOf(ref(0, "a")), area, metrics(mapOf("a" to 1)))
        assertTrue(plan.separatorUsed)
    }

    @Test
    fun `⑥ 单注超整页高标 oversize 并独占本页脚`() {
        // 12 行 × 20 = 240 > 200：单条即超整页高。
        val refs = listOf(ref(0, "tall"), ref(1, "after"))

        val plan = FootnotePlanner.plan(refs, area, metrics(mapOf("tall" to 12, "after" to 1)))

        assertEquals(1, plan.placed.size)
        assertTrue(plan.placed[0].oversize)
        assertEquals(1, plan.oversize.size)
        assertEquals("tall", plan.oversize[0].noteId)
        assertEquals(listOf("after"), plan.spill.map { it.noteId })
    }

    @Test
    fun `⑦ 回推正文行数按注文行位需求折算`() {
        val spill = listOf(ref(0, "a"), ref(1, "b"))
        val backshift = FootnoteBackshift.pull(
            spill = spill,
            footArea = area,
            bodyLineHeight = 20f,
            noteMetrics = metrics(mapOf("a" to 3, "b" to 3)),
            bodyRowsOnPage = 10,
        )

        assertEquals(6, backshift.rowsToPull)
        assertEquals(6, backshift.freedNoteRows)
        assertTrue(backshift.residualSpill.isEmpty())
    }

    @Test
    fun `⑧ 回推到位残余为零；正文行不足时给残余注`() {
        val spill = listOf(ref(0, "a"), ref(1, "b"))
        val enough = FootnoteBackshift.pull(
            spill, area, bodyLineHeight = 20f,
            noteMetrics = metrics(mapOf("a" to 3, "b" to 3)), bodyRowsOnPage = 10,
        )
        assertTrue(enough.residualSpill.isEmpty())

        val short = FootnoteBackshift.pull(
            spill, area, bodyLineHeight = 20f,
            noteMetrics = metrics(mapOf("a" to 3, "b" to 3)), bodyRowsOnPage = 2,
        )
        assertEquals(2, short.rowsToPull)
        assertEquals(2, short.freedNoteRows)
        assertEquals(listOf("a", "b"), short.residualSpill.map { it.noteId })
    }

    @Test
    fun `⑨ 无注时页脚为空且不留 separator`() {
        val plan = FootnotePlanner.plan(emptyList(), area, metrics(emptyMap()))

        assertTrue(plan.placed.isEmpty())
        assertTrue(plan.spill.isEmpty())
        assertTrue(plan.oversize.isEmpty())
        assertFalse(plan.separatorUsed)
        assertEquals(0, plan.occupiedRows)
        assertEquals(FootnoteStats.Empty, FootnoteStats.of(plan))
    }

    @Test
    fun `⑩ 统计与输入落位顺延超页高一致`() {
        val refs = listOf(ref(0, "a"), ref(1, "b"), ref(2, "tall"), ref(3, "after"))
        val plan = FootnotePlanner.plan(
            refs,
            area,
            metrics(mapOf("a" to 2, "b" to 3, "tall" to 12, "after" to 1)),
        )
        val stats = FootnoteStats.of(plan)

        assertEquals(3, stats.noteCount)
        assertEquals(1, stats.spillCount)
        assertEquals(1, stats.oversizeCount)
        assertEquals(17, stats.occupiedRows)
    }

    @Test
    fun `⑪ spill 保持注号序且不改写入参列表`() {
        val refs = listOf(ref(2, "c"), ref(0, "a"), ref(1, "b"))
        val original = refs.map { it.noteId }

        val plan = FootnotePlanner.plan(refs, area, metrics(mapOf("a" to 5, "b" to 5, "c" to 5)))

        assertEquals(listOf("b", "c"), plan.spill.map { it.noteId })
        assertEquals(original, refs.map { it.noteId })
    }

    @Test
    fun `⑫ 度量缺条目回退默认行负数按零兜底`() {
        val plannerMetrics = NoteMetrics.of(mapOf("a" to -3), fallback = 2)
        val plan = FootnotePlanner.plan(
            listOf(ref(0, "a"), ref(1, "missing")),
            area,
            plannerMetrics,
        )

        assertEquals(0, plan.placed[0].rows)
        assertEquals(2, plan.placed[1].rows)
        assertEquals(2, plan.occupiedRows)
    }
}
