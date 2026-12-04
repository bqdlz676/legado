package io.legado.app.core.text.layout.reposition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 位置锚点与重定位单测：锚点口径、字符命中 / 章末钳制 / 比例兜底 / 首页兜底、
 * 一致性比对、两锚四态、统计对账。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class RepositionTest {

    /** 夹具：本章 100 字、4 页、每页 5 行、每行 10 字（每页 50 字）。 */
    private fun fixtureLayout() = LayoutInfo(
        chapterCharLength = 100,
        pageCount = 4,
        linesPerPage = 5,
        charsPerLine = 10,
    )

    /** ① chapterIndex <0 判 invalid；章号钳 0 防下游崩。 */
    @Test
    fun `chapter index below zero is invalid`() {
        val anchor = Anchor.of(-1, 20, 0.2)
        assertTrue(anchor.invalid)
        assertEquals(0, anchor.chapterIndex)
    }

    /** ② charOffset <0 钳 0 并标 clamped。 */
    @Test
    fun `negative char offset clamps to zero and marked clamped`() {
        val anchor = Anchor.of(0, -5, 0.2)
        assertTrue(anchor.invalid)
        assertTrue(anchor.clamped)
        assertEquals(0, anchor.charOffset)
    }

    /** ③ ratio 越界钳回端点并标 clamped。 */
    @Test
    fun `out of range ratio clamps back and marked clamped`() {
        val high = Anchor.of(0, 20, 1.5)
        assertTrue(high.invalid)
        assertTrue(high.clamped)
        assertEquals(1.0, high.ratio, 1e-9)

        val low = Anchor.of(0, 20, -0.4)
        assertTrue(low.clamped)
        assertEquals(0.0, low.ratio, 1e-9)
    }

    /** ④ 字符偏移与比例齐全且有效时标 charPrimary。 */
    @Test
    fun `both components present and valid marked charPrimary`() {
        val anchor = Anchor.of(0, 20, 0.2)
        assertFalse(anchor.invalid)
        assertTrue(anchor.charPrimary)
    }

    /** ⑤ 偏移未超章长：按字符数折算页与行，标 charHit。 */
    @Test
    fun `offset within chapter length resolves by chars marked charHit`() {
        val rel = Relocate.relocate(Anchor.of(0, 25, 0.25), fixtureLayout())
        assertTrue(rel.charHit)
        assertFalse(rel.overLength)
        assertFalse(rel.ratioFallback)
        assertFalse(rel.invalidHome)
        assertEquals(25, rel.charOffset)
        assertEquals(0, rel.pageIndex)
        assertEquals(2, rel.lineInPage)
        assertEquals(25.0 / 99.0, rel.ratio, 1e-9)
    }

    /** ⑥ 偏移超新章长：钳到章末标 overLength，不跳进空区。 */
    @Test
    fun `offset over chapter length clamps to chapter end marked overLength`() {
        val rel = Relocate.relocate(Anchor.of(0, 150, 1.0), fixtureLayout())
        assertTrue(rel.overLength)
        assertFalse(rel.charHit)
        assertEquals(99, rel.charOffset)
        assertEquals(1, rel.pageIndex)
        assertEquals(4, rel.lineInPage)
        assertEquals(1.0, rel.ratio, 1e-9)
    }

    /** ⑦ 版式非法回落比例标 ratioFallback；比例也坏返首页标 invalidHome。 */
    @Test
    fun `invalid layout falls back to ratio and bad ratio goes invalid home`() {
        val badLayout = LayoutInfo(chapterCharLength = 100, pageCount = 0, linesPerPage = 5, charsPerLine = 10)

        val fallback = Relocate.relocate(Anchor.of(0, 25, 0.5), badLayout)
        assertTrue(fallback.ratioFallback)
        assertEquals(50, fallback.charOffset)
        assertEquals(0, fallback.pageIndex)

        val badRatioAnchor = Anchor.of(0, 10, -0.2)
        val home = Relocate.relocate(badRatioAnchor, badLayout)
        assertTrue(home.invalidHome)
        assertEquals(0, home.charOffset)
        assertEquals(0, home.pageIndex)
        assertEquals(0, home.lineInPage)
    }

    /** ⑧ 容差内标 stable；超容差标 drifted 且两个落点比例都保留。 */
    @Test
    fun `preserve stable within tolerance and drifted keeps both landing ratios`() {
        val near = Preserve.preserve(
            Relocation(0, 30, 0.30, 1, 2),
            Relocation(0, 31, 0.31, 1, 2),
            0.02,
        )
        assertTrue(near.stable)
        assertFalse(near.drifted)
        assertEquals(0.30, near.beforeRatio, 1e-9)
        assertEquals(0.31, near.afterRatio, 1e-9)

        val far = Preserve.preserve(
            Relocation(0, 30, 0.30, 1, 2),
            Relocation(0, 60, 0.60, 2, 1),
            0.02,
        )
        assertTrue(far.drifted)
        assertFalse(far.stable)
        assertEquals(0.30, far.beforeRatio, 1e-9)
        assertEquals(0.60, far.afterRatio, 1e-9)
    }

    /** ⑨ toleranceRatio ≤0（或 NaN）回落默认 0.02 标 assumed。 */
    @Test
    fun `non positive tolerance falls back to 0_02 marked assumed`() {
        val neg = Preserve.preserve(
            Relocation(0, 30, 0.30, 1, 2),
            Relocation(0, 31, 0.31, 1, 2),
            -1.0,
        )
        assertTrue(neg.assumed)
        assertTrue(neg.stable)

        val nan = Preserve.preserve(
            Relocation(0, 30, 0.30, 1, 2),
            Relocation(0, 31, 0.31, 1, 2),
            Double.NaN,
        )
        assertTrue(nan.assumed)
    }

    /** ⑩ 同一锚同一版式两次重定位逐值相等；compare 四态正确。 */
    @Test
    fun `relocate twice is equal and compare covers four states`() {
        val anchor = Anchor.of(2, 42, 0.42)
        val layout = fixtureLayout()
        val first = Relocate.relocate(anchor, layout)
        val second = Relocate.relocate(anchor, layout)
        assertEquals(first, second)

        val a = Anchor.of(0, 10, 0.1)
        assertEquals(CompareStatus.DIFF_CHAPTER, Compare.compare(a, Anchor.of(1, 10, 0.1)).status)
        assertFalse(Compare.compare(a, Anchor.of(1, 10, 0.1)).sameSpot)

        assertEquals(CompareStatus.SAME_SPOT, Compare.compare(a, Anchor.of(0, 11, 0.1)).status)
        assertTrue(Compare.compare(a, Anchor.of(0, 11, 0.1)).sameSpot)

        assertEquals(CompareStatus.NEAR_SPOT, Compare.compare(a, Anchor.of(0, 30, 0.1)).status)
        assertFalse(Compare.compare(a, Anchor.of(0, 30, 0.1)).sameSpot)

        val missingB = Compare.compare(a, null)
        assertEquals(CompareStatus.MISSING, missingB.status)
        assertFalse(missingB.sameSpot)

        val missingA = Compare.compare(null, a)
        assertEquals(CompareStatus.MISSING, missingA.status)
    }

    /** ⑪ 统计快照与录入逐项对账；平均 / 最大漂移按记录算。 */
    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = RepositionStats()
        stats.recordAnchor(Anchor.of(0, 20, 0.2))
        stats.recordAnchor(Anchor.of(-1, -5, 1.5))

        stats.recordRelocation(Relocation(0, 25, 0.25, 0, 2, charHit = true))
        stats.recordRelocation(Relocation(0, 99, 1.0, 1, 4, overLength = true))
        stats.recordRelocation(Relocation(0, 50, 0.5, 0, 0, ratioFallback = true))
        stats.recordRelocation(Relocation(0, 0, 0.0, 0, 0, invalidHome = true))

        stats.recordPreserve(PreserveResult(0.30, 0.31, 0.01, stable = true, drifted = false, assumed = false))
        stats.recordPreserve(PreserveResult(0.30, 0.60, 0.30, stable = false, drifted = true, assumed = false))
        stats.recordPreserve(PreserveResult(0.30, 0.31, 0.01, stable = true, drifted = false, assumed = true))

        stats.recordCompare(Compare.compare(Anchor.of(0, 10, 0.1), Anchor.of(1, 10, 0.1)))
        stats.recordCompare(Compare.compare(Anchor.of(0, 10, 0.1), Anchor.of(0, 11, 0.1)))
        stats.recordCompare(Compare.compare(Anchor.of(0, 10, 0.1), Anchor.of(0, 30, 0.1)))
        stats.recordCompare(Compare.compare(Anchor.of(0, 10, 0.1), null))

        val snap = stats.snapshot()
        assertEquals(2, snap.anchorCount)
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.clamped)
        assertEquals(1, snap.charPrimary)
        assertEquals(1, snap.charHit)
        assertEquals(1, snap.overLength)
        assertEquals(1, snap.ratioFallback)
        assertEquals(1, snap.invalidHome)
        assertEquals(2, snap.stable)
        assertEquals(1, snap.drifted)
        assertEquals(1, snap.assumed)
        assertEquals(1, snap.diffChapter)
        assertEquals(1, snap.sameSpot)
        assertEquals(1, snap.nearSpot)
        assertEquals(1, snap.missing)
        assertEquals(1, snap.chapterEndClamps)
        assertEquals((0.01 + 0.30 + 0.01) / 3.0, snap.averageDrift, 1e-9)
        assertEquals(0.30, snap.maxDrift, 1e-9)
    }
}
