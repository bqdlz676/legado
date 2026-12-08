package io.legado.app.core.host.puppetstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 动幅落阶测试：覆盖五档正常落阶、边界值归属、NaN/负值/超量程、幂等与空态。

class PuppetStepHostTest {

    private val host = PuppetStepHost()

    @Test
    fun `零动幅归入微档`() {
        val outcome = host.classify(0.0)
        assertTrue(outcome.isValid)
        assertEquals(0, outcome.tierIndex)
        assertEquals("微", outcome.label)
    }

    @Test
    fun `边界值十归入小档下限闭区间`() {
        val outcome = host.classify(10.0)
        assertEquals(1, outcome.tierIndex)
        assertEquals("小", outcome.label)
        assertTrue(outcome.boundaryHit)
    }

    @Test
    fun `边界值三十归入中档`() {
        val outcome = host.classify(30.0)
        assertEquals(2, outcome.tierIndex)
        assertEquals("中", outcome.label)
        assertTrue(outcome.boundaryHit)
    }

    @Test
    fun `边界值六十归入大档`() {
        val outcome = host.classify(60.0)
        assertEquals(3, outcome.tierIndex)
        assertEquals("大", outcome.label)
        assertTrue(outcome.boundaryHit)
    }

    @Test
    fun `边界值八十五归入剧档`() {
        val outcome = host.classify(85.0)
        assertEquals(4, outcome.tierIndex)
        assertEquals("剧", outcome.label)
        assertTrue(outcome.boundaryHit)
    }

    @Test
    fun `五归入微档`() {
        assertEquals(0, host.classify(5.0).tierIndex)
    }

    @Test
    fun `二十归入小档`() {
        assertEquals(1, host.classify(20.0).tierIndex)
    }

    @Test
    fun `四十五归入中档`() {
        assertEquals(2, host.classify(45.0).tierIndex)
    }

    @Test
    fun `七十归入大档`() {
        assertEquals(3, host.classify(70.0).tierIndex)
    }

    @Test
    fun `满量程一百归入剧档`() {
        val outcome = host.classify(100.0)
        assertEquals(4, outcome.tierIndex)
        assertEquals("剧", outcome.label)
    }

    @Test
    fun `NaN 判非有限值`() {
        val outcome = host.classify(Double.NaN)
        assertEquals(PuppetStepCode.NOT_FINITE, outcome.errorCode)
        assertFalse(outcome.isValid)
    }

    @Test
    fun `负动幅判负值非法`() {
        val outcome = host.classify(-5.0)
        assertEquals(PuppetStepCode.NEGATIVE, outcome.errorCode)
    }

    @Test
    fun `超量程判越界`() {
        val outcome = host.classify(120.0)
        assertEquals(PuppetStepCode.OVER_RANGE, outcome.errorCode)
    }

    @Test
    fun `无穷动幅判非有限值`() {
        val outcome = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(PuppetStepCode.NOT_FINITE, outcome.errorCode)
    }

    @Test
    fun `非边界样本压界标记为假`() {
        assertFalse(host.classify(11.0).boundaryHit)
    }

    @Test
    fun `同一动幅重复落阶结果一致`() {
        assertEquals(host.classify(45.0), host.classify(45.0))
    }

    @Test
    fun `空清单批量落阶返回空列表`() {
        assertTrue(host.classifyAll(emptyList()).isEmpty())
    }

    @Test
    fun `落阶区间与阶位表一致`() {
        val outcome = host.classify(45.0)
        val tier = PuppetStepTierTable.tiers()[outcome.tierIndex]
        assertEquals(tier.lower, outcome.lower, 1e-9)
        assertEquals(tier.upper, outcome.upper, 1e-9)
    }

    @Test
    fun `failure outcome keeps index minus one and zero bounds`() {
        val outcome = host.classify(-5.0)
        assertEquals(-1, outcome.tierIndex)
        assertEquals(0.0, outcome.lower, 1e-9)
        assertEquals(0.0, outcome.upper, 1e-9)
    }

    @Test
    fun `failure outcome weights zero and verb empty`() {
        val outcome = host.classify(120.0)
        assertEquals(0, outcome.weight)
        assertEquals("", outcome.verb)
    }
}
