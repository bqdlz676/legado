package io.legado.app.core.text.layout.notefall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注文降级阶梯内核单测：档位解析、需求折算、阶梯裁决、页脚预算、统计快照逐类断言。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class NoteFallKernelTest {

    private fun capacity(
        inlineW: Double = 1000.0,
        foot: Int = 10,
        end: Int = 10,
        charPx: Double = 10.0,
    ) = FallCapacity(inlineWidthPx = inlineW, footLines = foot, endnoteLines = end, charPx = charPx)

    private fun spec(
        allowInline: Boolean = true,
        allowFoot: Boolean = true,
        allowEndnote: Boolean = true,
    ) = FallSpec(allowInline = allowInline, allowFoot = allowFoot, allowEndnote = allowEndnote)

    /** ① 未知档位归 FOOT，标 assumed 并记 invalid；可识别档位不兜底。 */
    @Test
    fun `unknown tier falls back to foot marked assumed`() {
        val unknown = Tier.resolve("footnote-legacy")
        assertEquals(Tier.FOOT, unknown.tier)
        assertTrue(unknown.assumed)
        assertTrue(unknown.invalid)

        val known = Tier.resolve("INLINE")
        assertEquals(Tier.INLINE, known.tier)
        assertFalse(known.assumed)
        assertFalse(known.invalid)
    }

    /** ② order 优先级：INLINE < FOOT < ENDNOTE < DROP。 */
    @Test
    fun `order ranks inline below foot below endnote below drop`() {
        assertTrue(Tier.order(Tier.INLINE) < Tier.order(Tier.FOOT))
        assertTrue(Tier.order(Tier.FOOT) < Tier.order(Tier.ENDNOTE))
        assertTrue(Tier.order(Tier.ENDNOTE) < Tier.order(Tier.DROP))
        assertEquals(0, Tier.order(Tier.INLINE))
        assertEquals(3, Tier.order(Tier.DROP))
    }

    /** ③ INLINE 需宽 = 字数 × 字宽；FOOT 需行按每行可容字向上取整。 */
    @Test
    fun `inline width is chars times char px and foot lines round up`() {
        val need = Need().need("一二三四五六七八九十", inlineWidthPx = 100.0, charPx = 10.0)
        assertEquals(10, need.codePoints)
        assertEquals(100.0, need.inlineWidthPx, 1e-9)
        assertEquals(10, need.charsPerLine)
        assertEquals(1, need.footLines)

        val longer = Need().need("一二三四五六七八九十甲", inlineWidthPx = 100.0, charPx = 10.0)
        assertEquals(11, longer.codePoints)
        assertEquals(2, longer.footLines)
    }

    /** ④ 任一几何入参 ≤0（或非有限）判 invalid，INLINE 需求置零。 */
    @Test
    fun `non positive geometry inputs mark invalid`() {
        val zeroWidth = Need().need("甲", inlineWidthPx = 0.0, charPx = 10.0)
        assertTrue(zeroWidth.invalid)
        assertEquals(0.0, zeroWidth.inlineWidthPx, 1e-9)

        val negativeChar = Need().need("甲", inlineWidthPx = 100.0, charPx = -5.0)
        assertTrue(negativeChar.invalid)
        assertEquals(0, negativeChar.footLines)
    }

    /** ⑤ 字数 0 标 empty，需求置零。 */
    @Test
    fun `empty note marked empty`() {
        val need = Need().need("", inlineWidthPx = 100.0, charPx = 10.0)
        assertTrue(need.empty)
        assertEquals(0, need.codePoints)
        assertEquals(0.0, need.inlineWidthPx, 1e-9)
        assertFalse(need.invalid)
    }

    /** ⑥ 首档放得下：落 INLINE 标 accepted，无被拒档。 */
    @Test
    fun `first fitting tier accepted`() {
        val fall = Fall().fall("甲", capacity(), spec())
        assertEquals(Tier.INLINE, fall.tier)
        assertTrue(fall.accepted)
        assertFalse(fall.dropped)
        assertTrue(fall.rejected.isEmpty())
    }

    /** ⑦ 放不下的档记 rejected，缺口 = 需求 − 容量且为正。 */
    @Test
    fun `rejected tier records positive gap`() {
        val fall = Fall().fall("一二三四五六七八九十", capacity(inlineW = 50.0), spec())
        assertEquals(Tier.FOOT, fall.tier)
        assertTrue(fall.accepted)
        assertEquals(1, fall.rejected.size)
        val rejectedInline = fall.rejected.first()
        assertEquals(Tier.INLINE, rejectedInline.tier)
        assertTrue(rejectedInline.gap > 0.0)
    }

    /** ⑧ 三档可争取档全放不下：返 DROP 标 dropped，不返 null。 */
    @Test
    fun `all tiers rejected returns drop marked dropped`() {
        val fall = Fall().fall(
            "一二三四五六七八九十",
            capacity(inlineW = 10.0, foot = 0, end = 0),
            spec(),
        )
        assertEquals(Tier.DROP, fall.tier)
        assertFalse(fall.accepted)
        assertTrue(fall.dropped)
        assertEquals(3, fall.rejected.size)
    }

    /** ⑨ 规格跳过的档记 skipped；三档全禁判 invalid 返 DROP。 */
    @Test
    fun `skipped tiers recorded and all forbidden invalid to drop`() {
        val skipFoot = Fall().fall("甲", capacity(), spec(allowFoot = false))
        assertEquals(Tier.INLINE, skipFoot.tier)
        assertEquals(listOf(Tier.FOOT), skipFoot.skipped)

        val allForbidden = Fall().fall("甲", capacity(), spec(
            allowInline = false, allowFoot = false, allowEndnote = false,
        ))
        assertEquals(Tier.DROP, allForbidden.tier)
        assertTrue(allForbidden.invalid)
        assertEquals(3, allForbidden.skipped.size)
    }

    /** ⑩ 预算超装推章末标 overflowed；预算 ≤0 全部章末标 invalid；空表标 empty。 */
    @Test
    fun `budget overflows to endnote and invalid and empty cases`() {
        val planned = Budget().budget(
            listOf(BudgetNote("a", footLines = 2), BudgetNote("b", footLines = 1)),
            perPageFootLines = 2,
        )
        assertFalse(planned.empty)
        assertFalse(planned.invalid)
        assertEquals(Tier.FOOT, planned.notes[0].tier)
        assertEquals(Tier.ENDNOTE, planned.notes[1].tier)
        assertTrue(planned.notes[1].overflowed)
        assertEquals(1, planned.footCount)
        assertEquals(1, planned.endnoteCount)

        val invalidBudget = Budget().budget(listOf(BudgetNote("a", 2)), perPageFootLines = 0)
        assertTrue(invalidBudget.invalid)
        assertEquals(Tier.ENDNOTE, invalidBudget.notes[0].tier)
        assertTrue(invalidBudget.notes[0].invalid)

        val emptyPlan = Budget().budget(emptyList(), perPageFootLines = 3)
        assertTrue(emptyPlan.empty)
        assertEquals(0, emptyPlan.notes.size)
    }

    /** ⑪ 统计快照与录入序列逐项一致：落位档、各标记次数、最大缺口、平均档数。 */
    @Test
    fun `stats snapshot matches recorded input`() {
        val stats = NoteFallStats()

        stats.record(Tier.resolve("legacy"))
        stats.record(Fall().fall("甲", capacity(), spec()))
        stats.record(Fall().fall(
            "一二三四五六七八九十",
            capacity(inlineW = 10.0, foot = 0, end = 0),
            spec(),
        ))
        stats.record(BudgetedNote("b", Tier.ENDNOTE, overflowed = true, invalid = false))

        val snap = stats.snapshot()
        assertEquals(3, snap.noteCount)
        assertEquals(1, snap.acceptedCount)
        assertEquals(1, snap.droppedCount)
        assertEquals(3, snap.rejectedCount)
        assertEquals(1, snap.overflowedCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.byTier.getValue(Tier.INLINE))
        assertEquals(1, snap.byTier.getValue(Tier.DROP))
        assertEquals(1, snap.byTier.getValue(Tier.ENDNOTE))
        assertEquals(1, snap.droppedNoteCount)
        assertEquals(90.0, snap.maxGap, 1e-9)
        assertEquals((0 + 3 + 2).toDouble() / 3.0, snap.avgDegradeRungs, 1e-9)
    }
}
