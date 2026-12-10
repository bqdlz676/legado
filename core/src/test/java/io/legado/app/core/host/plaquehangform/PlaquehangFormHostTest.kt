package io.legado.app.core.host.plaquehangform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 匾面形制主机测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等与空态。
 * 断言口径：非法条目只校验错误码与回零，不校验几何值。
 */
class PlaquehangFormHostTest {

    private val host = PlaquehangFormHost()

    @Test
    fun `正常三参数给出正向间距框与金箔面积`() {
        val m = host.analyze(120.0, 40.0, 4)
        assertTrue(m.isValid)
        assertTrue(m.charGap > 0.0)
        assertTrue(m.charBox > 0.0)
        assertTrue(m.goldArea > 0.0)
    }

    @Test
    fun `单字匾字间距为零`() {
        val m = host.analyze(100.0, 35.0, 1)
        assertTrue(m.isValid)
        assertEquals(0.0, m.charGap, 1e-9)
    }

    @Test
    fun `字数为零返回字数非法错误码`() {
        val m = host.analyze(100.0, 35.0, 0)
        assertEquals(PlaquehangFormSpec.CODE_CHAR_COUNT_INVALID, m.errorCode)
    }

    @Test
    fun `负匾长返回长度非法错误码`() {
        val m = host.analyze(-10.0, 35.0, 3)
        assertEquals(PlaquehangFormSpec.CODE_LENGTH_INVALID, m.errorCode)
    }

    @Test
    fun `零匾长返回长度非法错误码`() {
        val m = host.analyze(0.0, 35.0, 3)
        assertEquals(PlaquehangFormSpec.CODE_LENGTH_INVALID, m.errorCode)
    }

    @Test
    fun `负匾高返回高度非法错误码`() {
        val m = host.analyze(100.0, -5.0, 3)
        assertEquals(PlaquehangFormSpec.CODE_HEIGHT_INVALID, m.errorCode)
    }

    @Test
    fun `NaN 长度返回非有限错误码且不抛异常`() {
        val m = host.analyze(Double.NaN, 35.0, 3)
        assertEquals(PlaquehangFormSpec.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `NaN 高度返回非有限错误码`() {
        val m = host.analyze(100.0, Double.NaN, 3)
        assertEquals(PlaquehangFormSpec.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `超上限匾长返回越界错误码`() {
        val m = host.analyze(PlaquehangFormSpec.MAX_LENGTH + 1.0, 40.0, 4)
        assertEquals(PlaquehangFormSpec.CODE_OVERSIZE, m.errorCode)
    }

    @Test
    fun `金箔面积含贴金冗余不小于内幅面积`() {
        val m = host.analyze(120.0, 40.0, 4)
        val innerArea = m.innerWidth * m.innerHeight
        assertTrue(m.goldArea >= innerArea)
    }

    @Test
    fun `单字框边长不超过内高`() {
        val m = host.analyze(120.0, 40.0, 4)
        assertTrue(m.charBox <= m.innerHeight)
    }

    @Test
    fun `同一输入两次解析结果等值幂等`() {
        val first = host.analyze(120.0, 40.0, 4)
        val second = host.analyze(120.0, 40.0, 4)
        assertEquals(first, second)
    }

    @Test
    fun `利用率落在零到一之间`() {
        val m = host.analyze(120.0, 40.0, 4)
        assertTrue(m.utilization >= 0.0)
        assertTrue(m.utilization <= 1.0)
    }

    @Test
    fun `空批量解析返回空表不抛异常`() {
        val rows = host.batchAnalyze(emptyList())
        assertTrue(rows.isEmpty())
    }

    @Test
    fun `批量混合合法非法条目各自保留错误码`() {
        val rows = host.batchAnalyze(
            listOf(Triple(120.0, 40.0, 4), Triple(-1.0, 40.0, 4), Triple(120.0, 0.0, 4))
        )
        assertEquals(3, rows.size)
        assertTrue(rows[0].isValid)
        assertEquals(PlaquehangFormSpec.CODE_LENGTH_INVALID, rows[1].errorCode)
        assertEquals(PlaquehangFormSpec.CODE_HEIGHT_INVALID, rows[2].errorCode)
    }

    @Test
    fun `统计空批次给出零值快照`() {
        val stats = PlaquehangFormStats()
        val snap = stats.summarize(emptyList())
        assertEquals(0, snap.total)
        assertEquals(0.0, snap.avgGoldArea, 1e-9)
    }

    @Test
    fun `length and height at lower bound stay valid`() {
        val m = host.analyze(PlaquehangFormSpec.MIN_LENGTH, PlaquehangFormSpec.MIN_HEIGHT, 1)
        assertTrue(m.isValid)
        assertEquals(PlaquehangFormSpec.CODE_OK, m.errorCode)
    }

    @Test
    fun `length at upper bound stays valid`() {
        val m = host.analyze(PlaquehangFormSpec.MAX_LENGTH, 40.0, 4)
        assertTrue(m.isValid)
        assertEquals(PlaquehangFormSpec.CODE_OK, m.errorCode)
    }
}
