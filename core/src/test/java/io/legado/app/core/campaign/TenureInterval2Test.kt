package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TenureIntervalJudge2.isInTenure2] 单测：正常区间、单年任期、跨公元前后、缺起点、
 * 缺终点，外加两端开闭标记各一组反例。纯 JVM，只用 org.junit。
 */
class TenureInterval2Test {

    @Test
    fun `year inside normal reign interval is in tenure`() {
        val interval = TenureInterval2(startYear = 220, endYear = 280)
        val verdict = TenureIntervalJudge2.isInTenure2(250, interval)

        assertTrue(verdict.inTenure)
        assertTrue(verdict.reason.contains("250"))
    }

    @Test
    fun `single year tenure with open end judges that year absent`() {
        val interval = TenureInterval2(startYear = 220, endYear = 220)
        val verdict = TenureIntervalJudge2.isInTenure2(220, interval)

        assertFalse(verdict.inTenure)
        assertTrue(verdict.reason.contains("单年任期"))
    }

    @Test
    fun `interval crossing bc boundary compares signed integers`() {
        val interval = TenureInterval2(startYear = -2, endYear = 3)

        assertTrue(TenureIntervalJudge2.isInTenure2(0, interval).inTenure)
        assertFalse(TenureIntervalJudge2.isInTenure2(-5, interval).inTenure)
        assertFalse(TenureIntervalJudge2.isInTenure2(4, interval).inTenure)
    }

    @Test
    fun `missing start year is undecidable with fixed reason`() {
        val interval = TenureInterval2(startYear = null, endYear = 280)
        val verdict = TenureIntervalJudge2.isInTenure2(250, interval)

        assertFalse(verdict.inTenure)
        assertEquals("缺少任期起点", verdict.reason)
    }

    @Test
    fun `missing end year is undecidable`() {
        val interval = TenureInterval2(startYear = 220, endYear = null)
        val verdict = TenureIntervalJudge2.isInTenure2(250, interval)

        assertFalse(verdict.inTenure)
        assertEquals("缺少任期终点", verdict.reason)
    }

    @Test
    fun `exclusive start and inclusive end each apply their own marker`() {
        val openStart = TenureInterval2(
            startYear = 220,
            endYear = 280,
            start = Boundary2.EXCLUSIVE,
            end = Boundary2.EXCLUSIVE,
        )
        assertFalse(TenureIntervalJudge2.isInTenure2(220, openStart).inTenure)

        val closedEnd = TenureInterval2(
            startYear = 220,
            endYear = 280,
            start = Boundary2.INCLUSIVE,
            end = Boundary2.INCLUSIVE,
        )
        assertTrue(TenureIntervalJudge2.isInTenure2(280, closedEnd).inTenure)
    }
}
