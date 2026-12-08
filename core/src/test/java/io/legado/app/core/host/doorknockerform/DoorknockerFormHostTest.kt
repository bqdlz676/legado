package io.legado.app.core.host.doorknockerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铺首形制 Host 测试（JUnit4）。
 * 覆盖：正常计算、区间边界（0/1/极大/NaN）、非法入参、几何关系、幂等、空态、等值归属。
 */
class DoorknockerFormHostTest {

    @Test
    fun `合法三径计算返回 OK`() {
        val r = DoorknockerFormHost.compute(120.0, 140.0, 12.0)
        assertEquals(FORM_OK, r.status)
        assertTrue(r.weightG > 0.0)
        assertTrue(r.beastWeightG > 0.0)
    }

    @Test
    fun `衔环自重按圆环体折算为正`() {
        val w = DoorknockerFormHost.torusWeightG(140.0, 12.0)
        assertTrue(w > 0.0)
        // 粗环应重于细环：同中径下截面径越大用料越多。
        val thin = DoorknockerFormHost.torusWeightG(140.0, 6.0)
        assertTrue(w > thin)
    }

    @Test
    fun `叩击面宽度为截面径的零点六倍`() {
        val w = DoorknockerFormHost.strikeWidthMm(12.0)
        assertEquals(7.2, w, 1e-6)
    }

    @Test
    fun `门板额定承重按兽面径每毫米零点一二千克`() {
        val load = DoorknockerFormHost.panelLoadKg(120.0)
        assertEquals(14.4, load, 1e-6)
    }

    @Test
    fun `兽面径低于下限返回 FACE 错误`() {
        val r = DoorknockerFormHost.compute(10.0, 40.0, 6.0)
        assertEquals(FORM_ERR_FACE, r.status)
    }

    @Test
    fun `兽面径高于上限返回 FACE 错误`() {
        val r = DoorknockerFormHost.compute(500.0, 140.0, 12.0)
        assertEquals(FORM_ERR_FACE, r.status)
    }

    @Test
    fun `环径为零返回 RING 错误`() {
        val r = DoorknockerFormHost.compute(120.0, 0.0, 6.0)
        assertEquals(FORM_ERR_RING, r.status)
    }

    @Test
    fun `环径低于下限返回 RING 错误`() {
        val r = DoorknockerFormHost.compute(120.0, 20.0, 6.0)
        assertEquals(FORM_ERR_RING, r.status)
    }

    @Test
    fun `截面径为零返回 BAR 错误`() {
        val r = DoorknockerFormHost.compute(120.0, 140.0, 0.0)
        assertEquals(FORM_ERR_BAR, r.status)
    }

    @Test
    fun `截面径高于上限返回 BAR 错误`() {
        val r = DoorknockerFormHost.compute(120.0, 140.0, 80.0)
        assertEquals(FORM_ERR_BAR, r.status)
    }

    @Test
    fun `兽面径为 NaN 返回 NAN 错误`() {
        val r = DoorknockerFormHost.compute(Double.NaN, 140.0, 12.0)
        assertEquals(FORM_ERR_NAN, r.status)
    }

    @Test
    fun `环径为 NaN 返回 NAN 错误`() {
        val r = DoorknockerFormHost.compute(120.0, Double.NaN, 12.0)
        assertEquals(FORM_ERR_NAN, r.status)
    }

    @Test
    fun `截面径不小于环径返回 RELATION 错误`() {
        // ring=40 已过 RING_MIN 30、bar=40 落在 [BAR_MIN, BAR_MAX] 内，bar>=ring 触几何关系分支；
        // 原先 ring=20 在区间闸先返 RING，到不了关系判定，与上方“环径低于下限”用例自相矛盾。
        val r = DoorknockerFormHost.compute(120.0, 40.0, 40.0)
        assertEquals(FORM_ERR_RELATION, r.status)
    }

    @Test
    fun `环径宽出兽面超一成二返回 RELATION 错误`() {
        val r = DoorknockerFormHost.compute(100.0, 130.0, 10.0)
        assertEquals(FORM_ERR_RELATION, r.status)
    }

    @Test
    fun `超挂判定：挂重超过额定承重时裕度小于一`() {
        val margin = DoorknockerFormHost.safetyMargin(1.0, 2000.0, 0.0)
        assertTrue(margin < 1.0)
        assertTrue(DoorknockerFormHost.isOverloaded(
            DoorknockerFormResult(FORM_OK, 1.0, 1.0, 1.0, margin, 0.0, "")
        ))
    }

    @Test
    fun `同一入参两次计算结果一致即幂等`() {
        val a = DoorknockerFormHost.compute(120.0, 140.0, 12.0)
        val b = DoorknockerFormHost.compute(120.0, 140.0, 12.0)
        assertEquals(a.status, b.status)
        assertTrue(DoorknockerFormHost.closeEnough(a.weightG, b.weightG))
        assertTrue(DoorknockerFormHost.closeEnough(a.margin, b.margin))
    }

    @Test
    fun `非法结果各项物理量回退为零`() {
        val r = DoorknockerFormHost.compute(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(0.0, r.weightG, 1e-9)
        assertEquals(0.0, r.strikeWidthMm, 1e-9)
        assertEquals(0.0, r.panelLoadKg, 1e-9)
        assertEquals(0.0, r.margin, 1e-9)
    }

    @Test
    fun `统计层按错误码归桶且空批次不出错`() {
        val batch = listOf(
            DoorknockerFormHost.compute(120.0, 140.0, 12.0),
            DoorknockerFormHost.compute(10.0, 40.0, 6.0),
            DoorknockerFormHost.compute(120.0, 0.0, 6.0)
        )
        val stats = DoorknockerFormStats.summarize(batch)
        assertEquals(3, stats.total)
        assertEquals(1, stats.validCount)
        assertEquals(2, stats.errorCount)
        assertEquals(1, DoorknockerFormStats.errorCountOf(stats, FORM_ERR_FACE))
        assertEquals(1, DoorknockerFormStats.errorCountOf(stats, FORM_ERR_RING))
        val empty = DoorknockerFormStats.summarize(emptyList())
        assertEquals(0, empty.total)
        assertEquals(0.0, DoorknockerFormStats.validRate(empty), 1e-9)
    }
}
