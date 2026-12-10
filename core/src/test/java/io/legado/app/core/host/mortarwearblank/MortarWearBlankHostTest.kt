package io.legado.app.core.host.mortarwearblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：空身 / 零半径 / 负重 / 全 NaN / 极巨 / 极微逐类钉死，
 * 另覆盖不抛异常、区间夹紧、幂等与空态。
 */
class MortarWearBlankHostTest {

    private val host = MortarWearBlankHost()

    private fun resolved(state: MortarWearBlankState): MortarWearBlankResult =
        (state as MortarWearBlankState.Resolved).result

    @Test
    fun `三段全零归空碓身`() {
        assertEquals(BlankKind.EMPTY_BODY, resolved(host.resolve(0.0, 0.0, 0.0)).kind)
    }

    @Test
    fun `轮半径为零归零轮半径`() {
        val result = resolved(host.resolve(0.0, 3.0, 20.0))
        assertEquals(BlankKind.ZERO_RADIUS, result.kind)
    }

    @Test
    fun `碓头重为负归负碓头重`() {
        val result = resolved(host.resolve(1.0, 3.0, -5.0))
        assertEquals(BlankKind.NEG_HEAD, result.kind)
    }

    @Test
    fun `三段全 NaN 归全 NaN`() {
        val result = resolved(host.resolve(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankKind.ALL_NAN, result.kind)
    }

    @Test
    fun `半径超上限归极巨`() {
        val result = resolved(host.resolve(9999.0, 3.0, 20.0))
        assertEquals(BlankKind.HUGE, result.kind)
    }

    @Test
    fun `杆长低于下限归极微`() {
        val result = resolved(host.resolve(1.0, 0.02, 20.0))
        assertEquals(BlankKind.TINY, result.kind)
    }

    @Test
    fun `结果对象永不为 null`() {
        val result = resolved(host.resolve(1.0, 3.0, 20.0))
        assertNotNull(result)
        assertNotNull(result.note)
    }

    @Test
    fun `正无穷入参不抛异常且归极巨`() {
        val result = resolved(host.resolve(Double.POSITIVE_INFINITY, 3.0, 20.0))
        assertEquals(BlankKind.HUGE, result.kind)
    }

    @Test
    fun `纠正后的半径落在合法区间`() {
        val result = resolved(host.resolve(9999.0, 0.02, -5.0))
        assertTrue(result.radius >= MORTAR_WEAR_RADIUS_MIN)
        assertTrue(result.radius <= MORTAR_WEAR_RADIUS_MAX)
    }

    @Test
    fun `合格入参归 NORMAL`() {
        assertEquals(BlankKind.NORMAL, resolved(host.resolve(1.0, 3.0, 20.0)).kind)
    }

    @Test
    fun `同入参两次兜底幂等`() {
        val first = resolved(host.resolve(1.0, 0.02, -5.0))
        val second = resolved(host.resolve(1.0, 0.02, -5.0))
        assertEquals(first.kind, second.kind)
        assertEquals(first.weight, second.weight, 1e-12)
    }

    @Test
    fun `负重量被抬到下限`() {
        val result = resolved(host.resolve(1.0, 3.0, -5.0))
        assertEquals(MORTAR_WEAR_WEIGHT_MIN, result.weight, 1e-12)
    }

    @Test
    fun `极巨半径被压到上限`() {
        val result = resolved(host.resolve(9999.0, 3.0, 20.0))
        assertEquals(MORTAR_WEAR_RADIUS_MAX, result.radius, 1e-12)
    }

    @Test
    fun `无参落 Empty 态`() {
        assertTrue(host.resolve() is MortarWearBlankState.Empty)
    }

    @Test
    fun `全 NaN 三段回落默认值`() {
        val result = resolved(host.resolve(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(MORTAR_WEAR_DEFAULT_RADIUS, result.radius, 1e-12)
        assertEquals(MORTAR_WEAR_DEFAULT_LEVER, result.lever, 1e-12)
        assertEquals(MORTAR_WEAR_DEFAULT_WEIGHT, result.weight, 1e-12)
    }

    @Test
    fun `极微杆长被抬到下限`() {
        val result = resolved(host.resolve(1.0, 0.02, 20.0))
        assertEquals(MORTAR_WEAR_LEVER_MIN, result.lever, 1e-12)
    }

    @Test
    fun `audit lists corrected segments and empty for normal`() {
        val huge = resolved(host.resolve(9999.0, 3.0, 20.0))
        assertEquals(1, host.auditCount(host.audit(9999.0, 3.0, 20.0, huge)))
        val normal = resolved(host.resolve(1.0, 3.0, 20.0))
        assertTrue(host.audit(1.0, 3.0, 20.0, normal).isEmpty())
    }

    @Test
    fun `fallback kinds count and all kinds count`() {
        assertEquals(6, host.fallbackKindCount())
        assertEquals(7, host.allKinds().size)
        assertTrue(host.withinBounds(resolved(host.resolve(1.0, 3.0, 20.0))))
    }

    @Test
    fun `boundary legal values stay normal`() {
        val low = resolved(host.resolve(0.05, 0.1, 0.5))
        val high = resolved(host.resolve(5.0, 8.0, 500.0))
        assertEquals(BlankKind.NORMAL, low.kind)
        assertEquals(BlankKind.NORMAL, high.kind)
    }

    @Test
    fun `sanitize scalar falls back to default on non finite`() {
        assertEquals(20.0, host.sanitizeWeight(Double.NaN), 1e-12)
        assertEquals(0.5, host.sanitizeWeight(0.1), 1e-12)
    }

    @Test
    fun `empty state stats snapshot and state fallback guard`() {
        val empty = host.toStats(MortarWearBlankState.Empty)
        assertEquals("", empty.kindLabel)
        assertFalse(empty.isFallback)
        assertFalse(host.stateIsFallback(MortarWearBlankState.Empty))
    }
}
