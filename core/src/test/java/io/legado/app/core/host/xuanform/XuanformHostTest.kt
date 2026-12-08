package io.legado.app.core.host.xuanform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宣纸扩散形态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class XuanformHostTest {

    private fun host() = XuanformHost()

    private fun inspect(h: XuanformHost, radius: Int, opacity: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(radius = radius, opacity = opacity, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal ring resolves ready with derived form`() {
        val h = host()
        inspect(h, 12, 80)
        assertTrue(h.state.resolved)
        assertEquals(12, h.state.radius)
        assertEquals(80, h.state.opacity)
        assertEquals(8, h.state.haloRadius)
        assertEquals(72, h.state.centerConcentration)
        assertEquals(50, h.state.edgeSharpness)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("xuanform-ready", h.state.messageKey)
        assertEquals("xuanform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(0, h.reasonCode)
    }

    @Test
    fun `radius one keeps near zero halo`() {
        val h = host()
        inspect(h, 1, 80)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.haloRadius)
        assertEquals(72, h.state.centerConcentration)
        assertEquals(76, h.state.edgeSharpness)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `opacity exactly ten degrades faint`() {
        // 等值归属：不透明度踩 FAINT_BOUND=10 归极淡一侧，不进 Ready。
        val h = host()
        inspect(h, 12, 10)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.FAINT, h.state.reason)
        assertEquals("xuanform-faint", h.state.messageKey)
        assertEquals("xuanform-advice-thicken-ink", h.state.adviceKey)
        assertEquals(8, h.state.haloRadius)
        assertEquals(9, h.state.centerConcentration)
        assertEquals(6, h.state.edgeSharpness)
        assertEquals(FormMark.FAINT, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `opacity eleven is ready`() {
        val h = host()
        inspect(h, 12, 11)
        assertTrue(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `radius exactly one fifty degrades wide`() {
        // 等值归属：半径踩 WIDE_BOUND=150 归极散一侧，不进 Ready。
        val h = host()
        inspect(h, 150, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.WIDE, h.state.reason)
        assertEquals("xuanform-wide", h.state.messageKey)
        assertEquals("xuanform-advice-narrow-ring", h.state.adviceKey)
        assertEquals(100, h.state.haloRadius)
        assertEquals(72, h.state.centerConcentration)
        assertEquals(9, h.state.edgeSharpness)
        assertEquals(FormMark.WIDE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `radius one forty nine is ready`() {
        val h = host()
        inspect(h, 149, 80)
        assertTrue(h.state.resolved)
        assertEquals(99, h.state.haloRadius)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `radius zero reports empty`() {
        val h = host()
        inspect(h, 0, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.RADIUS_ZERO, h.state.reason)
        assertEquals("xuanform-radius-zero", h.state.messageKey)
        assertEquals("xuanform-advice-set-radius", h.state.adviceKey)
        assertEquals(0, h.state.radius)
        assertEquals(80, h.state.opacity)
        assertEquals(0, h.state.haloRadius)
        assertEquals(0, h.state.centerConcentration)
        assertEquals(0, h.state.edgeSharpness)
        assertEquals(FormMark.RADIUS_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.radiusZeroCount)
    }

    @Test
    fun `opacity zero reports empty`() {
        val h = host()
        inspect(h, 12, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.OPACITY_ZERO, h.state.reason)
        assertEquals("xuanform-opacity-zero", h.state.messageKey)
        assertEquals("xuanform-advice-set-opacity", h.state.adviceKey)
        assertEquals(12, h.state.radius)
        assertEquals(0, h.state.opacity)
        assertEquals(8, h.state.haloRadius)
        assertEquals(0, h.state.centerConcentration)
        assertEquals(FormMark.OPACITY_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.opacityZeroCount)
    }

    @Test
    fun `negative radius fails`() {
        val h = host()
        inspect(h, -1, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("xuanform-radius-negative", h.lastHint)
        assertEquals(XuanformHost.CODE_INVALID_RADIUS, h.reasonCode)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative opacity fails`() {
        val h = host()
        inspect(h, 12, -1)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("xuanform-opacity-illegal", h.lastHint)
        assertEquals(XuanformHost.CODE_INVALID_OPACITY, h.reasonCode)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `opacity over hundred fails`() {
        val h = host()
        inspect(h, 12, 101)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(XuanformHost.CODE_INVALID_OPACITY, h.reasonCode)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `radius over max fails too wide`() {
        // 极大边界：半径 201 超上限，拒收并记 tooWide，不抛异常。
        val h = host()
        inspect(h, 201, 80)
        assertEquals(FormMark.WIDE, h.lastMark)
        assertEquals("xuanform-radius-too-wide", h.lastHint)
        assertEquals(XuanformHost.CODE_RADIUS_TOO_WIDE, h.reasonCode)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.tooWideCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `same input twice idempotent and accumulates stats`() {
        val h = host()
        inspect(h, 12, 80)
        val first = h.state
        inspect(h, 12, 80)
        val second = h.state
        assertEquals(first, second)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 12, 80)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.state.radius)
        assertEquals(0, h.state.opacity)
        // 累计统计不清零：Reset 只清结论，打点历史保留。
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `snapshot keys stable and match counters`() {
        val h = host()
        inspect(h, 0, 80)
        inspect(h, 12, 0)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["emptyCount"])
        assertEquals(1, snap["radiusZeroCount"])
        assertEquals(1, snap["opacityZeroCount"])
    }
}
