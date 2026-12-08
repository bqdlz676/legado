package io.legado.app.core.host.reedmouthblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底包测试：逐态覆盖工厂输入、夹取结果、不可恢复标志与空态幂等。
 * 六类工况必须各返回确定对象，禁止 null、禁止抛异常。
 */
class ReedmouthBlankHostTest {

    private val host = ReedmouthBlankHost()

    @Test
    fun `空笛管归入 EMPTY 且参数为零`() {
        val r = host.guard(ReedmouthBlankInput.empty())
        assertEquals(ReedmouthBlankStatus.EMPTY, r.status)
        assertNotNull(r)
        assertEquals(0.0, r.lengthMm, 1e-9)
        assertEquals(0.0, r.boreMm, 1e-9)
        assertFalse(r.recovered)
    }

    @Test
    fun `零内径归入 ZERO_BORE 容积为零`() {
        val r = host.guard(ReedmouthBlankInput.zeroBore())
        assertEquals(ReedmouthBlankStatus.ZERO_BORE, r.status)
        assertEquals(0.0, r.cavityVolumeMm3, 1e-9)
        assertFalse(r.recovered)
    }

    @Test
    fun `负壁厚归入 NEGATIVE_WALL 并夹为零`() {
        val r = host.guard(ReedmouthBlankInput.negativeWall())
        assertEquals(ReedmouthBlankStatus.NEGATIVE_WALL, r.status)
        assertEquals(0.0, r.wallMm, 1e-9)
        assertTrue(r.recovered)
    }

    @Test
    fun `全 NaN 归入 ALL_NAN 清洗为零不抛异常`() {
        val r = host.guard(ReedmouthBlankInput.allNaN())
        assertEquals(ReedmouthBlankStatus.ALL_NAN, r.status)
        assertEquals(0.0, r.lengthMm, 1e-9)
        assertEquals(0.0, r.boreMm, 1e-9)
        assertEquals(0.0, r.wallMm, 1e-9)
        assertFalse(r.recovered)
    }

    @Test
    fun `极巨归入 OVERSIZE 逐值夹到上限`() {
        val r = host.guard(ReedmouthBlankInput.oversize())
        assertEquals(ReedmouthBlankStatus.OVERSIZE, r.status)
        assertEquals(ReedmouthBlankInput.LENGTH_MAX, r.lengthMm, 1e-9)
        assertEquals(ReedmouthBlankInput.BORE_MAX, r.boreMm, 1e-9)
        assertEquals(ReedmouthBlankInput.WALL_MAX, r.wallMm, 1e-9)
        assertTrue(r.recovered)
    }

    @Test
    fun `极微归入 UNDERSIZE 逐值夹到下限`() {
        val r = host.guard(ReedmouthBlankInput.undersize())
        assertEquals(ReedmouthBlankStatus.UNDERSIZE, r.status)
        assertEquals(ReedmouthBlankInput.LENGTH_MIN, r.lengthMm, 1e-9)
        assertEquals(ReedmouthBlankInput.BORE_MIN, r.boreMm, 1e-9)
        assertEquals(ReedmouthBlankInput.WALL_MIN, r.wallMm, 1e-9)
        assertTrue(r.recovered)
    }

    @Test
    fun `区间内正常输入归入 OK`() {
        val r = host.guard(600.0, 18.0, 4.0)
        assertEquals(ReedmouthBlankStatus.OK, r.status)
        assertTrue(r.cavityVolumeMm3 > 0.0)
        assertTrue(r.recovered)
    }

    @Test
    fun `六个工厂各自返回非空确定对象`() {
        val cases = listOf(
            ReedmouthBlankInput.empty(),
            ReedmouthBlankInput.zeroBore(),
            ReedmouthBlankInput.negativeWall(),
            ReedmouthBlankInput.allNaN(),
            ReedmouthBlankInput.oversize(),
            ReedmouthBlankInput.undersize()
        )
        for (input in cases) {
            assertNotNull(host.guard(input))
        }
    }

    @Test
    fun `同一兜底输入两次判定幂等一致`() {
        val a = host.guard(ReedmouthBlankInput.oversize())
        val b = host.guard(ReedmouthBlankInput.oversize())
        assertEquals(a.status, b.status)
        assertEquals(a.lengthMm, b.lengthMm, 1e-9)
        assertEquals(a.boreMm, b.boreMm, 1e-9)
        assertEquals(a.wallMm, b.wallMm, 1e-9)
    }

    @Test
    fun `空工厂直调不抛异常`() {
        val r = host.guard(ReedmouthBlankInput.empty())
        assertEquals(ReedmouthBlankStatus.EMPTY, r.status)
    }

    @Test
    fun `零内径容积恒为零`() {
        val r = host.guard(500.0, 0.0, 3.0)
        assertEquals(0.0, r.cavityVolumeMm3, 1e-9)
    }

    @Test
    fun `极巨夹取后参数落在允许闭区间内`() {
        val r = host.guard(ReedmouthBlankInput.oversize())
        assertTrue(r.lengthMm in ReedmouthBlankInput.LENGTH_MIN..ReedmouthBlankInput.LENGTH_MAX)
        assertTrue(r.boreMm in ReedmouthBlankInput.BORE_MIN..ReedmouthBlankInput.BORE_MAX)
        assertTrue(r.wallMm in ReedmouthBlankInput.WALL_MIN..ReedmouthBlankInput.WALL_MAX)
    }

    @Test
    fun `批次汇总逐态计数且六类兜底齐备`() {
        val results = listOf(
            host.guard(ReedmouthBlankInput.empty()),
            host.guard(ReedmouthBlankInput.zeroBore()),
            host.guard(ReedmouthBlankInput.negativeWall()),
            host.guard(ReedmouthBlankInput.allNaN()),
            host.guard(ReedmouthBlankInput.oversize()),
            host.guard(ReedmouthBlankInput.undersize())
        )
        val summary = ReedmouthBlankStats().summarize(results)
        assertEquals(6, summary.total)
        for (status in ReedmouthBlankStatus.entries) {
            assertTrue((summary.byStatus[status] ?: -1) >= 0)
        }
        assertEquals(3, summary.recoveredCount)
        assertEquals(3, summary.unrecoveredCount)
    }

    @Test
    fun `不可恢复件清单只含未恢复状态`() {
        val results = listOf(
            host.guard(ReedmouthBlankInput.allNaN()),
            host.guard(ReedmouthBlankInput.oversize()),
            host.guard(ReedmouthBlankInput.zeroBore())
        )
        val unrecovered = ReedmouthBlankStats().unrecovered(results)
        assertEquals(2, unrecovered.size)
        assertTrue(unrecovered.all { !it.recovered })
    }

    @Test
    fun `部分参数 NaN 仍归 ALL_NAN 不混入其他态`() {
        val r = host.guard(Double.NaN, 18.0, 4.0)
        assertEquals(ReedmouthBlankStatus.ALL_NAN, r.status)
    }

    @Test
    fun `汇总空列表返回全零台账`() {
        val summary = ReedmouthBlankStats().summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.recoveredCount)
        assertEquals(0, summary.unrecoveredCount)
    }

    @Test
    fun `lower bound endpoints resolve as ok`() {
        val r = host.guard(ReedmouthBlankInput.LENGTH_MIN, ReedmouthBlankInput.BORE_MIN, ReedmouthBlankInput.WALL_MIN)
        assertEquals(ReedmouthBlankStatus.OK, r.status)
        assertTrue(r.issueFields.isEmpty())
        assertTrue(r.recovered)
    }

    @Test
    fun `upper bound endpoints resolve as ok`() {
        val r = host.guard(ReedmouthBlankInput.LENGTH_MAX, ReedmouthBlankInput.BORE_MAX, ReedmouthBlankInput.WALL_MAX)
        assertEquals(ReedmouthBlankStatus.OK, r.status)
        assertTrue(r.issueFields.isEmpty())
    }
}
