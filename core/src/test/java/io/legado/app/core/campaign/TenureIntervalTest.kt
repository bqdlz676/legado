package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [isInTenure] 单测：正常区间、单年任期、跨公元前后、缺起点、缺终点，
 * 外加起点开区间、终点闭区间两端口径各一组。纯 JVM，只用 org.junit。
 */
class TenureIntervalTest {

    @Test
    fun `year inside normal reign interval is in tenure`() {
        val interval = TenureInterval(startYear = 220, endYear = 280)
        val verdict = isInTenure(250, interval)

        assertTrue(verdict.inTenure)
        assertTrue(verdict.reason.contains("250"))
    }

    @Test
    fun `single year tenure with open end judges that year absent`() {
        val interval = TenureInterval(startYear = 220, endYear = 220)
        val verdict = isInTenure(220, interval)

        assertFalse(verdict.inTenure)
        assertTrue(verdict.reason.contains("单年任期"))
    }

    @Test
    fun `cross era negative to positive numeric comparison holds`() {
        val interval = TenureInterval(startYear = -2, endYear = 3)

        assertTrue(isInTenure(1, interval).inTenure)
        assertTrue(isInTenure(-2, interval).inTenure)
        assertFalse(isInTenure(3, interval).inTenure)
    }

    @Test
    fun `missing start year judges absent with fixed reason`() {
        val interval = TenureInterval(startYear = null, endYear = 280)
        val verdict = isInTenure(250, interval)

        assertFalse(verdict.inTenure)
        assertEquals("缺少任期起点", verdict.reason)
    }

    @Test
    fun `missing end year judges absent with fixed reason`() {
        val interval = TenureInterval(startYear = 220, endYear = null)
        val verdict = isInTenure(250, interval)

        assertFalse(verdict.inTenure)
        assertEquals("缺少任期终点", verdict.reason)
    }

    @Test
    fun `exclusive start excludes start year itself`() {
        val interval = TenureInterval(
            startYear = 220,
            endYear = 280,
            start = Boundary.EXCLUSIVE,
        )

        assertFalse(isInTenure(220, interval).inTenure)
        assertTrue(isInTenure(221, interval).inTenure)
    }

    @Test
    fun `inclusive end includes end year itself`() {
        val interval = TenureInterval(
            startYear = 220,
            endYear = 280,
            end = Boundary.INCLUSIVE,
        )

        assertTrue(isInTenure(280, interval).inTenure)
        assertFalse(isInTenure(281, interval).inTenure)
    }
}
