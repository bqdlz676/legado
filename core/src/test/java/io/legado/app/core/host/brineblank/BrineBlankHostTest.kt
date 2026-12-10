package io.legado.app.core.host.brineblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：六类输入各成一例，另覆盖安全值钳制、幂等、空态与统计口径。
 * 所有用例断言返回对象字段有限且非 null，守住“禁 null、禁异常”铁律。
 */
class BrineBlankHostTest {

    private val host = BrineBlankHost()

    @Test
    fun `空记录归空盐田`() {
        val r = host.sanitize(BlankInput(100.0, 0.2, 8.0, null))
        assertEquals(BlankKind.EMPTY_FIELD, r.kind)
    }

    @Test
    fun `零卤深归零卤深桶`() {
        val r = host.sanitize(BlankInput(100.0, 0.0, 8.0, "p1"))
        assertEquals(BlankKind.ZERO_DEPTH, r.kind)
    }

    @Test
    fun `负面积归负面积桶`() {
        val r = host.sanitize(BlankInput(-12.0, 0.2, 8.0, "p2"))
        assertEquals(BlankKind.NEG_AREA, r.kind)
    }

    @Test
    fun `三参全 NaN 归全 NaN 桶`() {
        val r = host.sanitize(BlankInput(Double.NaN, Double.NaN, Double.NaN, "p3"))
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    @Test
    fun `超上限归极巨桶`() {
        val r = host.sanitize(BlankInput(AREA_MAX_M2 + 5000.0, 0.2, 8.0, "p4"))
        assertEquals(BlankKind.HUGE, r.kind)
    }

    @Test
    fun `低于下限归极微桶`() {
        val r = host.sanitize(BlankInput(0.001, 0.2, 8.0, "p5"))
        assertEquals(BlankKind.TINY, r.kind)
    }

    @Test
    fun `正常输入归正常态`() {
        val r = host.sanitize(BlankInput(120.0, 0.25, 7.0, "p6"))
        assertEquals(BlankKind.VALID, r.kind)
        assertFalse(r.recovered)
    }

    @Test
    fun `兜底安全值均为有限确定值`() {
        val r = host.sanitize(BlankInput(-12.0, Double.NaN, -3.0, "p7"))
        assertTrue(r.safeArea.isFinite())
        assertTrue(r.safeDepth.isFinite())
        assertTrue(r.safeEvapMmPerDay.isFinite())
        assertTrue(r.normalizedId.isNotEmpty())
    }

    @Test
    fun `负面积钳到面积下限`() {
        val r = host.sanitize(BlankInput(-12.0, 0.2, 8.0, "p8"))
        assertEquals(AREA_MIN_M2, r.safeArea, 1e-9)
    }

    @Test
    fun `极巨面积钳到上限`() {
        val r = host.sanitize(BlankInput(AREA_MAX_M2 + 5000.0, 0.2, 8.0, "p9"))
        assertEquals(AREA_MAX_M2, r.safeArea, 1e-9)
    }

    @Test
    fun `全 NaN 兜底给默认蒸发量`() {
        val r = host.sanitize(BlankInput(Double.NaN, Double.NaN, Double.NaN, "p10"))
        assertEquals(DEFAULT_EVAP_MM, r.safeEvapMmPerDay, 1e-9)
        assertEquals(DEFAULT_AREA_M2, r.safeArea, 1e-9)
    }

    @Test
    fun `幂等同输入两次兜底类型一致`() {
        val input = BlankInput(-12.0, 0.0, 8.0, "p11")
        val a = host.sanitize(input)
        val b = host.sanitize(input)
        assertEquals(a.kind, b.kind)
        assertEquals(a.safeArea, b.safeArea, 1e-9)
    }

    @Test
    fun `空列表批量返回空结果集`() {
        val rs = host.sanitizeAll(emptyList())
        assertTrue(rs.isEmpty())
    }

    @Test
    fun `null 列表批量返回空结果集不抛异常`() {
        val rs = host.sanitizeAll(null)
        assertTrue(rs.isEmpty())
    }

    @Test
    fun `统计各桶计数正确`() {
        val stats = BrineBlankStats()
        val rs = host.sanitizeAll(
            listOf(
                BlankInput(100.0, 0.0, 8.0, "a"),
                BlankInput(-1.0, 0.2, 8.0, "b"),
                BlankInput(120.0, 0.25, 7.0, "c")
            )
        )
        val summary = stats.summarize(rs)
        assertEquals(3, summary.total)
        assertEquals(1, stats.countOf(rs, BlankKind.ZERO_DEPTH))
        assertEquals(1, stats.countOf(rs, BlankKind.NEG_AREA))
        assertEquals(1, stats.countOf(rs, BlankKind.VALID))
    }

    @Test
    fun `兜底回收率统计正确`() {
        val stats = BrineBlankStats()
        val rs = host.sanitizeAll(
            listOf(
                BlankInput(100.0, 0.0, 8.0, "a"),
                BlankInput(120.0, 0.25, 7.0, "b")
            )
        )
        val summary = stats.summarize(rs)
        assertEquals(1, summary.fallbackCount)
        assertEquals(1, summary.recoveredCount)
        assertEquals(0.5, summary.recoveredRate, 1e-9)
    }

    @Test
    fun `单个 NaN 被钳默认值且可计算`() {
        val r = host.sanitize(BlankInput(Double.NaN, 0.2, 8.0, "p17"))
        assertEquals(DEFAULT_AREA_M2, r.safeArea, 1e-9)
        assertTrue(r.safeDepth.isFinite())
    }
}
