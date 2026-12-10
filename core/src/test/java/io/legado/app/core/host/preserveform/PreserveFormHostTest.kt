package io.legado.app.core.host.preserveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 果料形制纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PreserveFormHostTest {

    private fun host() = PreserveFormHost()

    private fun inspect(h: PreserveFormHost, weight: Double, moisture: Double, diameter: Double) {
        h.dispatch(FormEvent.Inspect(freshWeight = weight, moisture = moisture, diameter = diameter, nowMs = 0L))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal inspect resolves ready with conservation math`() {
        val h = host()
        inspect(h, 1000.0, 0.80, 60.0)
        assertTrue(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
        // 干物质 = 1000 × (1 − 0.80) = 200 克。
        assertEquals(200.0, h.state.dryMatter, 1e-9)
        // 成品量 = 200 / (1 − 0.30) ≈ 285.714 克。
        assertEquals(200.0 / 0.70, h.state.preservedYield, 1e-9)
        // 失水 = 1000 − 成品量 ≈ 714.286 克。
        assertEquals(1000.0 - 200.0 / 0.70, h.state.waterLost, 1e-9)
        // 基准含水率下糖比 0.55，需糖 550 克。
        assertEquals(550.0, h.state.sugarNeeded, 1e-9)
        assertEquals(1000.0, h.state.advisedWeight, 1e-9)
    }

    @Test
    fun `moisture zero is valid boundary`() {
        val h = host()
        inspect(h, 500.0, 0.0, 40.0)
        assertTrue(h.state.resolved)
        assertEquals(500.0, h.state.dryMatter, 1e-9)
        assertEquals(500.0 / 0.70, h.state.preservedYield, 1e-9)
    }

    @Test
    fun `moisture one is valid boundary`() {
        val h = host()
        inspect(h, 1000.0, 1.0, 60.0)
        assertTrue(h.state.resolved)
        assertEquals(0.0, h.state.dryMatter, 1e-9)
        assertEquals(0.0, h.state.preservedYield, 1e-9)
    }

    @Test
    fun `moisture above one invalid`() {
        val h = host()
        inspect(h, 1000.0, 1.20, 60.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.MOISTURE_INVALID, h.state.reason)
        assertEquals(FormMark.MOISTURE_INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.moistureInvalidCount)
    }

    @Test
    fun `moisture below zero invalid`() {
        val h = host()
        inspect(h, 1000.0, -0.05, 60.0)
        assertEquals(FormReason.MOISTURE_INVALID, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.moistureInvalidCount)
    }

    @Test
    fun `diameter zero is valid boundary`() {
        val h = host()
        inspect(h, 500.0, 0.80, 0.0)
        assertTrue(h.state.resolved)
        assertEquals(0.0, h.state.diameter, 1e-9)
    }

    @Test
    fun `diameter upper bound is valid boundary`() {
        val h = host()
        inspect(h, 500.0, 0.80, 150.0)
        assertTrue(h.state.resolved)
        assertEquals(150.0, h.state.diameter, 1e-9)
    }

    @Test
    fun `diameter above upper bound invalid`() {
        val h = host()
        inspect(h, 500.0, 0.80, 151.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.DIAMETER_INVALID, h.state.reason)
        assertEquals(FormMark.DIAMETER_INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(3, h.reasonCode)
        assertEquals(1, h.stats.diameterInvalidCount)
    }

    @Test
    fun `negative diameter invalid`() {
        val h = host()
        inspect(h, 500.0, 0.80, -1.0)
        assertEquals(FormReason.DIAMETER_INVALID, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `zero weight reports empty`() {
        val h = host()
        inspect(h, 0.0, 0.80, 60.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.WEIGHT_ZERO, h.state.reason)
        assertEquals(FormMark.WEIGHT_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.zeroWeightCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(500.0, h.state.advisedWeight, 1e-9)
    }

    @Test
    fun `negative weight invalid`() {
        val h = host()
        inspect(h, -10.0, 0.80, 60.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.INVALID, h.state.reason)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(5, h.reasonCode)
    }

    @Test
    fun `nan input attributed separately`() {
        val h = host()
        inspect(h, Double.NaN, 0.80, 60.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.NAN_INPUT, h.state.reason)
        assertEquals(FormMark.NAN_INPUT, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `infinite input attributed as nan`() {
        val h = host()
        inspect(h, 1000.0, Double.POSITIVE_INFINITY, 60.0)
        assertEquals(FormReason.NAN_INPUT, h.state.reason)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `high moisture raises sugar ratio within clamp`() {
        val h = host()
        inspect(h, 1000.0, 0.90, 60.0)
        assertTrue(h.state.resolved)
        // 高出基准 0.10，糖比 0.55 + 0.05 = 0.60，需糖 600 克。
        assertEquals(600.0, h.state.sugarNeeded, 1e-9)
    }

    @Test
    fun `inspect twice with same input is idempotent`() {
        val h = host()
        inspect(h, 800.0, 0.75, 55.0)
        val first = h.state
        inspect(h, 800.0, 0.75, 55.0)
        val second = h.state
        assertEquals(first, second)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 1000.0, 0.80, 60.0)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `water lost never negative`() {
        val h = host()
        inspect(h, 100.0, 0.0, 30.0)
        assertTrue(h.state.waterLost >= 0.0)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 1000.0, 0.80, 60.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["zeroWeightCount"])
        assertEquals(0, snap["nanCount"])
        assertEquals(0, snap["moistureInvalidCount"])
        assertEquals(0, snap["diameterInvalidCount"])
    }

    @Test
    fun `dry fruit clamps water lost to zero`() {
        val h = host()
        inspect(h, 100.0, 0.0, 30.0)
        assertEquals(0.0, h.state.waterLost, 1e-9)
    }

    @Test
    fun `below reference moisture keeps base sugar ratio`() {
        val h = host()
        inspect(h, 1000.0, 0.70, 60.0)
        assertEquals(550.0, h.state.sugarNeeded, 1e-9)
    }
}
