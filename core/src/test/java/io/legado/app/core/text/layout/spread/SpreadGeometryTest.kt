package io.legado.app.core.text.layout.spread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对开页布局与翻页动画几何单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑩：对开左右页不重叠留书脊、宽不足降级单页标 singleOnly、
 * 进度 0 在起点 1 在终点、越界钳制标 clamped、起点位 isFlat、阴影随角度衰减、
 * 过半判 FORWARD、反向速度覆盖进度判 BACK、首页向后被拒给合法目标、统计与输入一致；
 * 附末页向前被拒、单页请求不降级、进度恰为阈值三条边界用例。
 * 夹具页面宽 720、高 600，外白 16，书脊内白 12；几何单位与生产件同系。
 */
class SpreadGeometryTest {

    private companion object {
        const val PAGE_W = 720f
        const val PAGE_H = 600f
        const val OUTER = 16f
        const val SPINE_INSET = 12f
        const val MIN_PAGE_W = 200f
        const val EPS = 1e-3f
    }

    @Test
    fun `①对开左右页矩形不重叠且留书脊`() {
        val layout = SpreadLayout.of(
            pageWidth = PAGE_W,
            pageHeight = PAGE_H,
            requested = SpreadMode.SPREAD,
            spineInset = SPINE_INSET,
            minPageWidth = MIN_PAGE_W,
            outerMargin = OUTER,
        )

        assertTrue(layout.isSpread)
        val left = assertNotNull(layout.left)
        val right = assertNotNull(layout.right)

        // 书脊两侧内白：左页右沿不越过中线减内白，右页左沿不越过中线加内白。
        assertTrue(left.right <= layout.spineCenterX - SPINE_INSET + EPS)
        assertTrue(right.x >= layout.spineCenterX + SPINE_INSET - EPS)
        // 左右矩形互不重叠。
        assertTrue(left.right <= right.x + EPS)
        // 两页等宽摊开。
        assertEquals(left.width, right.width, EPS)
    }

    @Test
    fun `②宽不足降级单页并标 singleOnly`() {
        val layout = SpreadLayout.of(
            pageWidth = 300f,
            pageHeight = PAGE_H,
            requested = SpreadMode.SPREAD,
            spineInset = SPINE_INSET,
            minPageWidth = 180f,
            outerMargin = OUTER,
        )

        assertEquals(SpreadMode.SINGLE, layout.mode)
        assertTrue(layout.singleOnly)
        assertNull(layout.left)
        assertNull(layout.right)
        assertFalse(layout.isSpread)
    }

    @Test
    fun `③进度零页角在起点一在终点`() {
        val corner = PageCorner.of(CornerPoint(0f, 0f), CornerPoint(200f, 300f))

        val atStart = corner.cornerAt(0f)
        assertEquals(0f, atStart.point.x, EPS)
        assertEquals(0f, atStart.point.y, EPS)
        assertFalse(atStart.clamped)

        val atEnd = corner.cornerAt(1f)
        assertEquals(200f, atEnd.point.x, EPS)
        assertEquals(300f, atEnd.point.y, EPS)
        assertFalse(atEnd.clamped)
    }

    @Test
    fun `④进度越界钳制并标 clamped`() {
        val corner = PageCorner.of(CornerPoint(0f, 0f), CornerPoint(200f, 300f))

        val beforeStart = corner.cornerAt(-0.3f)
        assertTrue(beforeStart.clamped)
        assertEquals(0f, beforeStart.point.x, EPS)
        assertEquals(0f, beforeStart.point.y, EPS)

        val afterEnd = corner.cornerAt(1.4f)
        assertTrue(afterEnd.clamped)
        assertEquals(200f, afterEnd.point.x, EPS)
        assertEquals(300f, afterEnd.point.y, EPS)
    }

    @Test
    fun `⑤页角在起点时 isFlat 为真`() {
        val rest = CornerPoint(40f, 60f)
        val geometry = CurlGeometry.from(rest, rest, maxShadowWidth = 20f)

        assertTrue(geometry.isFlat)
        assertEquals(rest, geometry.segment.hinge)
        assertEquals(rest, geometry.segment.tip)
        assertEquals(0f, geometry.shadowWidth, EPS)
    }

    @Test
    fun `⑥阴影带随角度衰减角度越大越窄`() {
        val rest = CornerPoint(0f, 0f)
        // A 沿页边向下拽：侧向偏角近 0，阴影带取满宽。
        val alongEdge = CurlGeometry.from(rest, CornerPoint(0f, 100f), maxShadowWidth = 20f)
        // B 向侧面拽：侧向偏角近 π/2，阴影带压窄。
        val sideways = CurlGeometry.from(rest, CornerPoint(100f, 1f), maxShadowWidth = 20f)

        assertTrue(alongEdge.angle < sideways.angle)
        assertTrue(alongEdge.shadowWidth > sideways.shadowWidth)
        assertTrue(alongEdge.shadowWidth <= 20f + EPS)
        assertTrue(sideways.shadowWidth >= 0f)
    }

    @Test
    fun `⑦松手进度过半判 FORWARD`() {
        val decision = ReleaseDecision.decide(
            currentPage = 2,
            totalPages = 5,
            progress = 0.6f,
            velocity = 0f,
        )

        assertEquals(ReleaseVerdict.FORWARD, decision.verdict)
        assertEquals(3, decision.targetPage)
        assertTrue(decision.animate)
    }

    @Test
    fun `⑧反向速度覆盖进度判 BACK`() {
        // 进度已过半（按进度该向前），但抬手速度明显向后，速度方向覆盖进度。
        val decision = ReleaseDecision.decide(
            currentPage = 2,
            totalPages = 5,
            progress = 0.8f,
            velocity = -1f,
        )

        assertEquals(ReleaseVerdict.BACK, decision.verdict)
        assertEquals(1, decision.targetPage)
        assertTrue(decision.animate)
    }

    @Test
    fun `⑨首页向后翻被拒给合法目标`() {
        val decision = ReleaseDecision.decide(
            currentPage = 0,
            totalPages = 5,
            progress = 0.2f,
            velocity = -1f,
        )

        assertEquals(ReleaseVerdict.STAY, decision.verdict)
        assertEquals(0, decision.targetPage)
        assertFalse(decision.animate)
    }

    @Test
    fun `⑩统计与输入一致`() {
        val spreadLayout = SpreadLayout.of(
            pageWidth = PAGE_W,
            pageHeight = PAGE_H,
            requested = SpreadMode.SPREAD,
            spineInset = SPINE_INSET,
            minPageWidth = MIN_PAGE_W,
            outerMargin = OUTER,
        )
        val degradedLayout = SpreadLayout.of(
            pageWidth = 300f,
            pageHeight = PAGE_H,
            requested = SpreadMode.SPREAD,
            spineInset = SPINE_INSET,
            minPageWidth = 180f,
            outerMargin = OUTER,
        )
        val turn = ReleaseDecision.decide(2, 5, 0.7f, 0f)
        val rejected = ReleaseDecision.decide(0, 5, 0.2f, -1f)
        val corner = PageCorner.of(CornerPoint(0f, 0f), CornerPoint(200f, 300f))
        val clampedCorner = corner.cornerAt(-0.5f)
        val cleanCorner = corner.cornerAt(0.5f)

        var stats = SpreadStats.empty()
        stats = SpreadStats.recordLayout(spreadLayout, stats)
        stats = SpreadStats.recordLayout(degradedLayout, stats)
        stats = SpreadStats.recordTurn(turn, stats)
        stats = SpreadStats.recordTurn(rejected, stats)
        stats = SpreadStats.recordCorner(clampedCorner, stats)
        stats = SpreadStats.recordCorner(cleanCorner, stats)

        assertEquals(SpreadMode.SINGLE, stats.mode)
        assertEquals(1, stats.spreadCount)
        assertEquals(1, stats.degradeCount)
        assertEquals(1, stats.turnCount)
        assertEquals(1, stats.clampedCount)
    }

    @Test
    fun `末页向前翻被拒留住原位`() {
        val decision = ReleaseDecision.decide(
            currentPage = 4,
            totalPages = 5,
            progress = 0.9f,
            velocity = 1f,
        )

        assertEquals(ReleaseVerdict.STAY, decision.verdict)
        assertEquals(4, decision.targetPage)
        assertFalse(decision.animate)
    }

    @Test
    fun `单页请求不标降级`() {
        val layout = SpreadLayout.of(
            pageWidth = PAGE_W,
            pageHeight = PAGE_H,
            requested = SpreadMode.SINGLE,
            spineInset = SPINE_INSET,
            minPageWidth = MIN_PAGE_W,
            outerMargin = OUTER,
        )

        assertEquals(SpreadMode.SINGLE, layout.mode)
        assertFalse(layout.singleOnly)
    }

    @Test
    fun `进度恰为阈值按向前判`() {
        val decision = ReleaseDecision.decide(
            currentPage = 1,
            totalPages = 5,
            progress = 0.5f,
            velocity = 0f,
            forwardThreshold = 0.5f,
        )

        assertEquals(ReleaseVerdict.FORWARD, decision.verdict)
        assertEquals(2, decision.targetPage)
    }
}
