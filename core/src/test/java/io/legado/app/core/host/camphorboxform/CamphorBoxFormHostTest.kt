package io.legado.app.core.host.camphorboxform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 樟木箱—形制 Host 单测（JUnit4）。
 * 覆盖：正常下料、六面面积、内净容积、材积、边界值、非法入参、NaN、极巨、幂等、空态汇总。
 */
class CamphorBoxFormHostTest {

    private fun box(length: Double, width: Double, height: Double, thickness: Double) =
        CamphorBoxFormInput(length, width, height, thickness)

    @Test
    fun `正常箱体六面面积按展开口径计算`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        assertTrue(r.ok)
        assertEquals(80.0, r.topArea, 1e-9)
        assertEquals(80.0, r.bottomArea, 1e-9)
        assertEquals(60.0, r.frontArea, 1e-9)
        assertEquals(60.0, r.backArea, 1e-9)
        assertEquals(48.0, r.leftArea, 1e-9)
        assertEquals(48.0, r.rightArea, 1e-9)
        assertEquals(376.0, r.totalPanelArea, 1e-9)
    }

    @Test
    fun `内净三边各扣两倍板厚容积正确`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        assertTrue(r.ok)
        assertEquals(8.0, r.innerLength, 1e-9)
        assertEquals(6.0, r.innerWidth, 1e-9)
        assertEquals(4.0, r.innerHeight, 1e-9)
        assertEquals(192.0, r.innerVolume, 1e-9)
    }

    @Test
    fun `材积按展开面积乘板厚再上浮损耗`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        assertTrue(r.ok)
        val expected = 376.0 * 1.0 * (1.0 + CamphorBoxFormHost.WASTE_RATIO)
        assertEquals(expected, r.boardVolume, 1e-9)
        assertEquals(CamphorBoxFormHost.WASTE_RATIO, r.wasteRatio, 1e-9)
    }

    @Test
    fun `零箱长退回错误码一`() {
        val r = CamphorBoxFormHost.evaluate(box(0.0, 8.0, 6.0, 1.0))
        assertFalse(r.ok)
        assertEquals(CamphorBoxFormResult.ERR_LENGTH, r.errorCode)
        assertEquals(0.0, r.innerVolume, 1e-9)
    }

    @Test
    fun `零板厚退回错误码四`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 0.0))
        assertFalse(r.ok)
        assertEquals(CamphorBoxFormResult.ERR_THICKNESS, r.errorCode)
    }

    @Test
    fun `负箱宽退回错误码二`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, -3.0, 6.0, 1.0))
        assertFalse(r.ok)
        assertEquals(CamphorBoxFormResult.ERR_WIDTH, r.errorCode)
    }

    @Test
    fun `箱高为 NaN 退回非有限错误码六`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, Double.NaN, 1.0))
        assertFalse(r.ok)
        assertEquals(CamphorBoxFormResult.ERR_NON_FINITE, r.errorCode)
    }

    @Test
    fun `超上限箱长退回越界错误码一`() {
        val r = CamphorBoxFormHost.evaluate(box(CamphorBoxFormHost.MAX_DIM + 1.0, 8.0, 6.0, 1.0))
        assertFalse(r.ok)
        assertEquals(CamphorBoxFormResult.ERR_LENGTH, r.errorCode)
    }

    @Test
    fun `板厚过半退回错误码五`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 3.0))
        assertFalse(r.ok)
        assertEquals(CamphorBoxFormResult.ERR_TOO_THICK, r.errorCode)
    }

    @Test
    fun `同一次输入两次计算结果一致幂等`() {
        val input = box(12.0, 9.0, 7.0, 1.2)
        val first = CamphorBoxFormHost.evaluate(input)
        val second = CamphorBoxFormHost.evaluate(input)
        assertEquals(first, second)
    }

    @Test
    fun `空列表汇总返回零值不抛异常`() {
        val s = CamphorBoxFormStats.summarize(emptyList())
        assertEquals(0, s.sampleCount)
        assertEquals(0.0, s.avgInnerVolume, 1e-9)
        assertEquals(0.0, s.maxPanelArea, 1e-9)
        assertTrue(s.errorCodeCounts.isEmpty())
    }

    @Test
    fun `汇总合法计数平均容积与材积累计正确`() {
        val a = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        val b = CamphorBoxFormHost.evaluate(box(20.0, 10.0, 8.0, 1.5))
        val s = CamphorBoxFormStats.summarize(listOf(a, b))
        assertEquals(2, s.sampleCount)
        assertEquals(2, s.validCount)
        assertEquals(0, s.invalidCount)
        assertEquals((a.innerVolume + b.innerVolume) / 2.0, s.avgInnerVolume, 1e-9)
        assertEquals(a.boardVolume + b.boardVolume, s.totalBoardVolume, 1e-9)
    }

    @Test
    fun `下边界最小边长与最小板厚合法`() {
        val r = CamphorBoxFormHost.evaluate(box(CamphorBoxFormHost.MIN_DIM, 2.0, 2.0, CamphorBoxFormHost.MIN_THICKNESS))
        assertTrue(r.ok)
    }

    @Test
    fun `非法结果各面板面积字段均为零`() {
        val r = CamphorBoxFormHost.evaluate(box(-1.0, -2.0, -3.0, -0.5))
        assertFalse(r.ok)
        assertEquals(0.0, r.topArea, 1e-9)
        assertEquals(0.0, r.bottomArea, 1e-9)
        assertEquals(0.0, r.frontArea, 1e-9)
        assertEquals(0.0, r.backArea, 1e-9)
        assertEquals(0.0, r.leftArea, 1e-9)
        assertEquals(0.0, r.rightArea, 1e-9)
    }

    @Test
    fun `下料单视图逐面回带尺寸`() {
        val input = box(10.0, 8.0, 6.0, 1.0)
        val r = CamphorBoxFormHost.evaluate(input)
        val panels = CamphorBoxFormHost.panelsOf(input, r)
        assertEquals(6, panels.size)
        assertEquals("盖板", panels[0].label)
        assertEquals(10.0, panels[0].length, 1e-9)
        assertEquals(8.0, panels[0].width, 1e-9)
    }

    @Test
    fun `合法占比与失败原因归类可统计`() {
        val a = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        val b = CamphorBoxFormHost.evaluate(box(0.0, 8.0, 6.0, 1.0))
        val ratio = CamphorBoxFormStats.validRatio(listOf(a, b))
        assertEquals(0.5, ratio, 1e-9)
        assertEquals(CamphorBoxFormResult.ERR_LENGTH, CamphorBoxFormStats.singleFailureCause(listOf(b)))
    }

    @Test
    fun `方位面积直取六面映射`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        assertEquals(80.0, CamphorBoxFormHost.areaOfFace(r, CamphorBoxFace.TOP), 1e-9)
        assertEquals(48.0, CamphorBoxFormHost.areaOfFace(r, CamphorBoxFace.LEFT), 1e-9)
        assertEquals(60.0, CamphorBoxFormHost.areaOfFace(r, CamphorBoxFace.BACK), 1e-9)
    }

    @Test
    fun `外廓体积合法正非法归零`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        assertEquals(480.0, CamphorBoxFormHost.outerVolume(box(10.0, 8.0, 6.0, 1.0)), 1e-9)
        assertEquals(0.0, CamphorBoxFormHost.outerVolume(box(0.0, 8.0, 6.0, 1.0)), 1e-9)
    }

    @Test
    fun `填充比内净除外廓非法回落零`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        assertEquals(0.4, CamphorBoxFormHost.fillRatio(box(10.0, 8.0, 6.0, 1.0), r), 1e-9)
        val bad = CamphorBoxFormHost.evaluate(box(0.0, 8.0, 6.0, 1.0))
        assertEquals(0.0, CamphorBoxFormHost.fillRatio(box(0.0, 8.0, 6.0, 1.0), bad), 1e-9)
    }

    @Test
    fun `长宽比宽非正归零`() {
        assertEquals(1.25, CamphorBoxFormHost.aspectRatio(box(10.0, 8.0, 6.0, 1.0)), 1e-9)
        assertEquals(0.0, CamphorBoxFormHost.aspectRatio(box(10.0, 0.0, 6.0, 1.0)), 1e-9)
    }

    @Test
    fun `下料块数幅面非正兜底零`() {
        val r = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        assertEquals(1, CamphorBoxFormHost.estimateBoardCount(r, 40.0, 20.0))
        assertEquals(0, CamphorBoxFormHost.estimateBoardCount(r, 0.0, 20.0))
    }

    @Test
    fun `较大面积取两值上限`() {
        assertEquals(80.0, CamphorBoxFormHost.largerArea(80.0, 48.0), 1e-9)
    }

    @Test
    fun `结果描述合法带面材非法带回退`() {
        val ok = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        val bad = CamphorBoxFormHost.evaluate(box(0.0, 8.0, 6.0, 1.0))
        assertTrue(CamphorBoxFormHost.describe(ok).contains("376.0"))
        assertTrue(CamphorBoxFormHost.describe(bad).startsWith("越界"))
    }

    @Test
    fun `方位序号越序兜底盖板`() {
        assertEquals(CamphorBoxFace.TOP, CamphorBoxFace.at(9))
        assertEquals(CamphorBoxFace.FRONT, CamphorBoxFace.at(2))
    }

    @Test
    fun `缺陷率与按码计数互补`() {
        val a = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        val b = CamphorBoxFormHost.evaluate(box(0.0, 8.0, 6.0, 1.0))
        assertEquals(0.5, CamphorBoxFormStats.defectRate(listOf(a, b)), 1e-9)
        assertEquals(1, CamphorBoxFormStats.countByCode(listOf(a, b), CamphorBoxFormResult.ERR_LENGTH))
    }

    @Test
    fun `材积峰值均值与面材极差`() {
        val a = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        val b = CamphorBoxFormHost.evaluate(box(20.0, 10.0, 8.0, 1.5))
        assertEquals(b.boardVolume, CamphorBoxFormStats.peakBoardVolume(listOf(a, b)), 1e-9)
        assertEquals((a.boardVolume + b.boardVolume) / 2.0, CamphorBoxFormStats.avgBoardVolume(listOf(a, b)), 1e-9)
        assertEquals((376.0 + 880.0) / 2.0, CamphorBoxFormStats.avgPanelArea(listOf(a, b)), 1e-9)
        assertEquals(504.0, CamphorBoxFormStats.panelAreaSpread(listOf(a, b)), 1e-9)
    }

    @Test
    fun `容积最大件与全合法无失败因`() {
        val a = CamphorBoxFormHost.evaluate(box(10.0, 8.0, 6.0, 1.0))
        val b = CamphorBoxFormHost.evaluate(box(20.0, 10.0, 8.0, 1.5))
        assertEquals(b.innerVolume, CamphorBoxFormStats.largestVolumeResult(listOf(a, b))!!.innerVolume, 1e-9)
        assertEquals(null, CamphorBoxFormStats.singleFailureCause(listOf(a, b)))
    }
}
