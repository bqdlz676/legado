package io.legado.app.core.host.fillfragrance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装香分阶纯 JVM 单测：逐条对照派单判据，四档边界的高阶归属逐条锁死。
 * 覆盖五段正常落阶、四条边界、0/1 端点、NaN、越界、幂等、统计计数。
 */
class FillfragranceHostTest {

    private fun host() = FillfragranceHost()

    @Test
    fun `below first boundary cuts material`() {
        assertEquals(FillStage.CUT_MATERIAL, host().classify(0.05).stage)
    }

    @Test
    fun `between first and second boundary sews`() {
        assertEquals(FillStage.SEW, host().classify(0.25).stage)
    }

    @Test
    fun `between second and third boundary fills`() {
        assertEquals(FillStage.FILL, host().classify(0.45).stage)
    }

    @Test
    fun `between third and fourth boundary seals`() {
        assertEquals(FillStage.SEAL, host().classify(0.65).stage)
    }

    @Test
    fun `above fourth boundary ties cord`() {
        assertEquals(FillStage.TIE_CORD, host().classify(0.9).stage)
    }

    @Test
    fun `boundary b1 belongs to higher stage sew`() {
        // 左闭右开：等于 B1 已达缝制要求，归高阶缝制，不归裁料。
        val r = host().classify(FillfragranceBounds.B1)
        assertEquals(FillStage.SEW, r.stage)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `boundary b2 belongs to higher stage fill`() {
        val r = host().classify(FillfragranceBounds.B2)
        assertEquals(FillStage.FILL, r.stage)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `boundary b3 belongs to higher stage seal`() {
        val r = host().classify(FillfragranceBounds.B3)
        assertEquals(FillStage.SEAL, r.stage)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `boundary b4 belongs to higher stage tie cord`() {
        val r = host().classify(FillfragranceBounds.B4)
        assertEquals(FillStage.TIE_CORD, r.stage)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `porosity zero lands cut material`() {
        val r = host().classify(0.0)
        assertEquals(FillStage.CUT_MATERIAL, r.stage)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `porosity one lands tie cord`() {
        assertEquals(FillStage.TIE_CORD, host().classify(1.0).stage)
    }

    @Test
    fun `nan porosity returns nan input`() {
        val r = host().classify(Double.NaN)
        assertEquals(FillfragranceReason.NAN_INPUT, r.reason)
        assertFalse(r.resolved)
    }

    @Test
    fun `negative porosity returns out of range`() {
        assertEquals(FillfragranceReason.OUT_OF_RANGE, host().classify(-0.2).reason)
    }

    @Test
    fun `porosity above one returns out of range`() {
        assertEquals(FillfragranceReason.OUT_OF_RANGE, host().classify(1.2).reason)
    }

    @Test
    fun `stage minutes match its labor estimate`() {
        assertEquals(12, host().classify(0.25).minutes)
        assertEquals(4, host().classify(0.9).minutes)
    }

    @Test
    fun `double classify is idempotent`() {
        val h = host()
        val first = h.classify(0.45)
        val second = h.classify(0.45)
        assertEquals(first, second)
        assertEquals(first, h.state)
    }

    @Test
    fun `stats snapshot counts stages invalid and boundary`() {
        val h = host()
        h.classify(0.05)
        h.classify(0.35)
        h.classify(Double.NaN)
        h.classify(1.5)
        val s = h.stats()
        assertEquals(4, s.eventTotal)
        assertEquals(1, s.cutCount)
        assertEquals(1, s.fillCount)
        assertEquals(2, s.invalidCount)
        assertEquals(1, s.boundaryCount)
    }
}
