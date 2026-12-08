package io.legado.app.core.host.dimcurve

import io.legado.app.core.host.dimcurve.CurveShape
import io.legado.app.core.host.dimcurve.DimcurveEvent
import io.legado.app.core.host.dimcurve.DimcurveHost
import io.legado.app.core.host.dimcurve.DimcurveMark
import io.legado.app.core.host.dimcurve.DimcurveStage
import io.legado.app.core.host.dimcurve.DimcurveStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 亮度曲线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 浮点断言统一带 1e-4f 容差，禁裸 == 比 Float。
 */
class DimcurveHostTest {

    private val eps = 1e-4f

    private fun host() = DimcurveHost()

    @Test
    fun `initial state is empty sentinel with zero opacity`() {
        val h = host()
        assertEquals(DimcurveStage.Empty, h.stage)
        assertEquals(0, h.state.slider)
        assertEquals(CurveShape.LINEAR, h.state.shape)
        assertEquals(0f, h.state.opacity, eps)
        assertEquals(0.50f, h.state.contrastFloor, eps)
    }

    @Test
    fun `linear mid slider maps t to opacity and floor`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(50))
        assertEquals(50, h.state.slider)
        assertEquals(0.50f, h.state.opacity, eps)
        assertEquals(0.75f, h.state.contrastFloor, eps)
        assertEquals(DimcurveStage.Ready, h.stage)
    }

    @Test
    fun `quadratic mid slider maps t squared`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetShape(CurveShape.QUADRATIC))
        h.dispatch(DimcurveEvent.SetSlider(50))
        assertEquals(0.25f, h.state.opacity, eps)
        assertEquals(0.75f, h.state.contrastFloor, eps)
    }

    @Test
    fun `cubic endpoints and quarter give concrete opacity`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetShape(CurveShape.CUBIC))
        h.dispatch(DimcurveEvent.SetSlider(100))
        assertEquals(1.00f, h.state.opacity, eps)
        assertEquals(1.00f, h.state.contrastFloor, eps)
        h.dispatch(DimcurveEvent.SetSlider(25))
        assertEquals(0.015625f, h.state.opacity, eps)
        assertEquals(0.625f, h.state.contrastFloor, eps)
    }

    @Test
    fun `zero slider holds floor at minimum`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(0))
        assertEquals(0f, h.state.opacity, eps)
        assertEquals(0.50f, h.state.contrastFloor, eps)
        assertEquals(DimcurveMark.FLOORHOLD, h.lastMark)
        assertEquals(DimcurveStage.Degraded, h.stage)
    }

    @Test
    fun `slider ten is inside floor hold boundary`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(10))
        assertEquals(0.10f, h.state.opacity, eps)
        assertEquals(0.50f, h.state.contrastFloor, eps)
        assertEquals(1, h.stats.floorHoldCount)
    }

    @Test
    fun `slider above upper bound clamps to one hundred`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(130))
        assertEquals(100, h.state.slider)
        assertEquals(1.00f, h.state.opacity, eps)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(DimcurveMark.CLAMPED, h.lastMark)
        assertEquals(DimcurveStage.Degraded, h.stage)
    }

    @Test
    fun `slider below lower bound clamps to zero`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(-20))
        assertEquals(0, h.state.slider)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `floor bias lifts floor at high slider`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(100))
        h.dispatch(DimcurveEvent.SetFloorBias(0.30f))
        assertEquals(1.00f, h.state.contrastFloor, eps)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `floor bias cannot lift floor under hold`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(10))
        h.dispatch(DimcurveEvent.SetFloorBias(0.30f))
        assertEquals(0.50f, h.state.contrastFloor, eps)
        assertEquals(DimcurveMark.FLOORHOLD, h.lastMark)
    }

    @Test
    fun `shape switch counts shaped and keeps slider`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(60))
        h.dispatch(DimcurveEvent.SetShape(CurveShape.CUBIC))
        assertEquals(60, h.state.slider)
        assertEquals(CurveShape.CUBIC, h.state.shape)
        assertEquals(1, h.stats.shapeChangeCount)
        assertEquals(DimcurveMark.SHAPED, h.lastMark)
    }

    @Test
    fun `non finite bias fails with reason`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetFloorBias(Float.NaN))
        assertEquals(DimcurveStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `bias above upper bound clamps to max and floor stays in range`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(80))
        h.dispatch(DimcurveEvent.SetFloorBias(0.90f))
        assertEquals(1.00f, h.state.contrastFloor, eps)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `failed stage rejects later events`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetFloorBias(Float.POSITIVE_INFINITY))
        h.dispatch(DimcurveEvent.SetSlider(40))
        assertEquals(DimcurveStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetShape(CurveShape.QUADRATIC))
        h.dispatch(DimcurveEvent.SetSlider(77))
        h.dispatch(DimcurveEvent.Reset)
        assertEquals(DimcurveStage.Empty, h.stage)
        assertEquals(0, h.state.slider)
        assertEquals(CurveShape.LINEAR, h.state.shape)
        assertEquals(0f, h.state.opacity, eps)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(130))
        h.dispatch(DimcurveEvent.SetShape(CurveShape.CUBIC))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["shapeChangeCount"])
        val emptySnap = DimcurveStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `accepted slider increments success count`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(50))
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `snapshot carries all seven stat keys`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(50))
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "invalidCount", "clampedCount", "floorHoldCount", "shapeChangeCount", "successCount"),
            snap.keys,
        )
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(DimcurveEvent.SetSlider(130))
        h.dispatch(DimcurveEvent.Reset)
        assertEquals(1, h.stats.clampedCount)
    }
}
