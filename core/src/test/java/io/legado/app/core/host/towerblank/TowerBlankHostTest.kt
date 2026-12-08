package io.legado.app.core.host.towerblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 退化输入兜底测试。
 * 覆盖空折线、单点、零长、NaN、极多段、极短六类退化与正常路径，
 * 断言结果确定、不返 null、几何量不出 NaN。
 */
class TowerBlankHostTest {

    private fun pt(x: Double, y: Double) = TowerBlankPoint(x, y)

    @Test
    fun `空折线归入空类并补零值`() {
        val out = TowerBlankHost.safeAnalyze(emptyList())
        assertEquals(BlankCategory.EMPTY, out.category)
        assertEquals(TowerBlankHost.ERR_EMPTY, out.errorCode)
        assertEquals(0.0, out.safeLength, 1.0e-9)
    }

    @Test
    fun `单点归入单段类`() {
        val out = TowerBlankHost.safeAnalyze(listOf(pt(2.0, 3.0)))
        assertEquals(BlankCategory.SINGLE, out.category)
        assertEquals(TowerBlankHost.ERR_SINGLE, out.errorCode)
    }

    @Test
    fun `重合两点归入零长类`() {
        val out = TowerBlankHost.safeAnalyze(listOf(pt(7.0, 7.0), pt(7.0, 7.0)))
        assertEquals(BlankCategory.ZERO_LENGTH, out.category)
        assertEquals(0.0, out.safeLength, 1.0e-9)
    }

    @Test
    fun `全 NaN 坐标归入 NaN 类`() {
        val out = TowerBlankHost.safeAnalyze(
            listOf(pt(Double.NaN, Double.NaN), pt(Double.NaN, Double.NaN))
        )
        assertEquals(BlankCategory.ALL_NAN, out.category)
        assertEquals(TowerBlankHost.ERR_ALL_NAN, out.errorCode)
    }

    @Test
    fun `部分 NaN 同样归入 NaN 类`() {
        val out = TowerBlankHost.safeAnalyze(listOf(pt(0.0, 0.0), pt(Double.NaN, 1.0)))
        assertEquals(BlankCategory.ALL_NAN, out.category)
    }

    @Test
    fun `极多段归入超量类`() {
        val many = List(OVERFLOW_LIMIT + 1) { pt(it.toDouble(), 0.0) }
        val out = TowerBlankHost.safeAnalyze(many)
        assertEquals(BlankCategory.OVERFLOW, out.category)
        assertEquals(TowerBlankHost.ERR_OVERFLOW, out.errorCode)
        assertEquals(OVERFLOW_LIMIT + 1, out.pointCount)
    }

    @Test
    fun `极短折线归入极短类`() {
        val out = TowerBlankHost.safeAnalyze(listOf(pt(0.0, 0.0), pt(1.0e-9, 0.0)))
        assertEquals(BlankCategory.TOO_SHORT, out.category)
        assertEquals(TowerBlankHost.ERR_TOO_SHORT, out.errorCode)
    }

    @Test
    fun `正常折线归入正常类`() {
        val points = listOf(pt(0.0, 0.0), pt(10.0, 0.0), pt(10.0, 10.0))
        val out = TowerBlankHost.safeAnalyze(points)
        assertEquals(BlankCategory.NORMAL, out.category)
        assertEquals(TowerBlankHost.ERR_OK, out.errorCode)
        assertTrue(out.safeLength > 0.0)
    }

    @Test
    fun `任何输入结果都不为 null`() {
        val cases = listOf(
            emptyList(),
            listOf(pt(1.0, 1.0)),
            listOf(pt(0.0, 0.0), pt(Double.NaN, 0.0))
        )
        for (c in cases) {
            assertNotNull(TowerBlankHost.safeAnalyze(c))
        }
    }

    @Test
    fun `同输入两次兜底结果一致幂等`() {
        val points = listOf(pt(0.0, 0.0), pt(4.0, 0.0), pt(4.0, 3.0))
        assertEquals(TowerBlankHost.safeAnalyze(points), TowerBlankHost.safeAnalyze(points))
    }

    @Test
    fun `正常长度两点不算极短`() {
        val out = TowerBlankHost.safeAnalyze(listOf(pt(0.0, 0.0), pt(5.0, 0.0)))
        assertEquals(BlankCategory.NORMAL, out.category)
    }

    @Test
    fun `超量场景安全总长归零不崩`() {
        val many = List(OVERFLOW_LIMIT + 1) { pt(it.toDouble(), it.toDouble()) }
        val out = TowerBlankHost.safeAnalyze(many)
        assertEquals(0.0, out.safeLength, 1.0e-9)
        assertEquals(0, out.safeTurns)
    }

    @Test
    fun `每类兜底注记均非空`() {
        for (category in BlankCategory.values()) {
            assertTrue(TowerBlankHost.fallbackFor(category).isNotEmpty())
        }
    }

    @Test
    fun `安全围合度始终在零一之间`() {
        val cases = listOf(
            emptyList(),
            listOf(pt(1.0, 1.0)),
            listOf(pt(0.0, 0.0), pt(3.0, 4.0)),
            listOf(pt(Double.NaN, 0.0), pt(1.0, 1.0))
        )
        for (c in cases) {
            val out = TowerBlankHost.safeAnalyze(c)
            assertTrue(out.closure >= 0.0 && out.closure <= 1.0)
        }
    }

    @Test
    fun `类别与错误码一一对应`() {
        val out = TowerBlankHost.safeAnalyze(emptyList())
        assertEquals(TowerBlankHost.errorCodeOf(out.category), out.errorCode)
    }

    @Test
    fun `positiveInf coordinates rejected as all nan and length finite`() {
        val out = TowerBlankHost.safeAnalyze(
            listOf(pt(Double.POSITIVE_INFINITY, 0.0), pt(1.0, 1.0))
        )
        assertEquals(BlankCategory.ALL_NAN, out.category)
        assertEquals(TowerBlankHost.ERR_ALL_NAN, out.errorCode)
        assertTrue(out.safeLength.isFinite())
        assertTrue(out.closure.isFinite())
        assertFalse(out.safeLength.isNaN())
        assertFalse(out.closure.isNaN())
    }

    @Test
    fun `negativeInf coordinates do not overflow into snapshot`() {
        val out = TowerBlankHost.safeAnalyze(
            listOf(pt(Double.NEGATIVE_INFINITY, 1.0), pt(2.0, 1.0))
        )
        assertEquals(BlankCategory.ALL_NAN, out.category)
        assertEquals(0.0, out.safeLength, 1.0e-9)
        assertEquals(0.0, out.closure, 1.0e-9)
        assertTrue(out.safeLength.isFinite())
    }

    @Test
    fun `批次汇总分类计数与兜底占比正确`() {
        val outcomes = listOf(
            TowerBlankHost.safeAnalyze(emptyList()),
            TowerBlankHost.safeAnalyze(listOf(pt(1.0, 1.0))),
            TowerBlankHost.safeAnalyze(listOf(pt(0.0, 0.0), pt(10.0, 0.0), pt(10.0, 10.0)))
        )
        val snap = TowerBlankStats.summarize(outcomes)
        assertEquals(3, snap.total)
        assertEquals(2, snap.fallbackCount)
        assertEquals(2.0 / 3.0, snap.fallbackRate, 1.0e-9)
        assertEquals(1, snap.byCategory[BlankCategory.NORMAL])
        assertTrue(snap.crashFree)
    }

    @Test
    fun `空批次汇总各计数归零且不崩`() {
        val snap = TowerBlankStats.summarize(emptyList())
        assertEquals(0, snap.total)
        assertEquals(0.0, snap.avgSafeLength, 1.0e-9)
        assertTrue(snap.crashFree)
    }
}
