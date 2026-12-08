package io.legado.app.core.host.irisweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鸢尾纹花色加权纯 JVM 单测：正常排序 / 边界（0、100、并列）/ 非法入参 / 幂等 / 空态 / 方案切换六类齐，
 * 断言均为具体值。
 */
class IrisweightHostTest {

    private fun host() = IrisweightHost()

    private fun color(name: String, lightness: Int, saturation: Int) = ColorSample(name, lightness, saturation)

    private fun analyze(h: IrisweightHost, scheme: WeightScheme, vararg samples: ColorSample, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Analyze(samples = samples.toList(), scheme = scheme, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.EMPTY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `two colors sorted by vibrancy total`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("紫", 40, 80), color("白", 90, 20))
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.sampleCount)
        assertEquals("紫", h.state.topName)
        assertEquals(2, h.state.items.size)
        assertEquals(1, h.state.items[0].rank)
        assertEquals(2, h.state.items[1].rank)
        assertEquals(64, h.state.items[0].total)
        assertEquals(48, h.state.items[1].total)
    }

    @Test
    fun `contribution decomposition splits two channels`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("紫", 40, 80))
        val item = h.state.items.first()
        assertEquals(160, item.lightContrib)
        assertEquals(480, item.satContrib)
        assertEquals(64, item.total)
        assertEquals(1, item.rank)
    }

    @Test
    fun `scheme switch flips top color`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("紫", 40, 80), color("白", 90, 20))
        assertEquals("紫", h.state.topName)
        analyze(h, WeightScheme.SOFTNESS, color("紫", 40, 80), color("白", 90, 20))
        assertEquals("白", h.state.topName)
        assertEquals(56, h.state.items[1].total)
        assertEquals(62, h.state.items[0].total)
    }

    @Test
    fun `empty samples reports empty`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.EMPTY, h.state.reason)
        assertEquals("", h.state.topName)
        assertTrue(h.state.items.isEmpty())
        assertEquals(WeightMark.EMPTY, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `negative lightness fails`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("灰", -1, 50))
        assertEquals(WeightReason.LIGHTNESS_INVALID, h.state.reason)
        assertEquals(WeightMark.LIGHTNESS_INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.state.errorCode)
        assertEquals(0, h.state.badIndex)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `lightness over one hundred fails`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("亮", 101, 50))
        assertEquals(WeightReason.LIGHTNESS_INVALID, h.state.reason)
        assertEquals(1, h.state.errorCode)
    }

    @Test
    fun `negative saturation fails`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("灰", 50, -1))
        assertEquals(WeightReason.SATURATION_INVALID, h.state.reason)
        assertEquals(WeightMark.SATURATION_INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(2, h.state.errorCode)
    }

    @Test
    fun `saturation over one hundred fails`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("艳", 50, 101))
        assertEquals(WeightReason.SATURATION_INVALID, h.state.reason)
        assertEquals(2, h.state.errorCode)
    }

    @Test
    fun `channel zero and one hundred accepted`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("黑", 0, 0), color("极", 100, 100))
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.items[1].total)
        assertEquals(100, h.state.items[0].total)
    }

    @Test
    fun `tie broken by name ascending`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("乙", 50, 50), color("甲", 50, 50))
        // 第 3 轮 was=乙 为旧主件排序残留；当前实现并列按名升序破并列（IrisweightHost.kt L95 thenBy name），保留原期望。
        assertEquals("甲", h.state.items[0].name)
        assertEquals("乙", h.state.items[1].name)
        assertEquals(50, h.state.items[0].total)
        assertEquals(1, h.state.items[0].rank)
    }

    @Test
    fun `idempotent repeated analyze keeps same order`() {
        val h = host()
        val samples = listOf(color("紫", 40, 80), color("白", 90, 20))
        h.dispatch(WeightEvent.Analyze(samples, WeightScheme.VIBRANCY, 0L))
        val first = h.state.items.map { it.name }
        h.dispatch(WeightEvent.Analyze(samples, WeightScheme.VIBRANCY, 0L))
        assertEquals(first, h.state.items.map { it.name })
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("紫", 40, 80))
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.topName)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `scheme counts accumulate`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("紫", 40, 80))
        analyze(h, WeightScheme.SOFTNESS, color("白", 90, 20))
        analyze(h, WeightScheme.SOFTNESS, color("青", 60, 30))
        assertEquals(1, h.stats.vibrancyCount)
        assertEquals(2, h.stats.softnessCount)
        assertEquals(3, h.stats.readyCount)
    }

    @Test
    fun `bad index points to second sample`() {
        val h = host()
        analyze(h, WeightScheme.VIBRANCY, color("甲", 50, 50), color("乙", 50, -9))
        assertEquals(WeightReason.SATURATION_INVALID, h.state.reason)
        assertEquals(1, h.state.badIndex)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        analyze(h, WeightScheme.SOFTNESS, color("白", 90, 20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["vibrancyCount"])
        assertEquals(1, snap["softnessCount"])
    }
}
