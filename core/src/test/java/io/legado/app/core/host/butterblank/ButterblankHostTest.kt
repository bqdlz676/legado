package io.legado.app.core.host.butterblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态收口纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ButterblankHostTest {

    private fun host() = ButterblankHost()

    private fun resolve(h: ButterblankHost, span: Int, veins: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Resolve(wingspan = span, veinCount = veins, wingWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with blank copy key`() {
        val h = host()
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `complete inputs leave ready copy`() {
        val h = host()
        resolve(h, 100, 4, 80)
        assertEquals(BlankMark.READY, h.state.matched)
        assertEquals("butterblank-ready", h.state.copyKey)
        assertEquals("数据齐备，可进入压印流程", h.state.advice)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero wingspan lands span zero empty`() {
        val h = host()
        resolve(h, 0, 4, 80)
        assertEquals(BlankMark.SPAN_ZERO, h.state.matched)
        assertEquals("butterblank-span-zero", h.state.copyKey)
        assertEquals("补录翼展后再校验对称性", h.state.advice)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.spanZeroCount)
    }

    @Test
    fun `negative vein count lands vein illegal empty`() {
        val h = host()
        resolve(h, 100, -1, 80)
        assertEquals(BlankMark.VEIN_ILLEGAL, h.state.matched)
        assertEquals("butterblank-vein-illegal", h.state.copyKey)
        assertEquals("脉数不能为负，请回填正整数", h.state.advice)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.veinIllegalCount)
    }

    @Test
    fun `zero wing width lands width zero empty`() {
        val h = host()
        resolve(h, 100, 4, 0)
        assertEquals(BlankMark.WIDTH_ZERO, h.state.matched)
        assertEquals("butterblank-width-zero", h.state.copyKey)
        assertEquals("翼宽为零，无法测算翅脉间距", h.state.advice)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.widthZeroCount)
    }

    @Test
    fun `zero vein count lands degraded missing`() {
        val h = host()
        resolve(h, 100, 0, 80)
        assertEquals(BlankMark.VEIN_MISSING, h.state.matched)
        assertEquals("butterblank-vein-zero", h.state.copyKey)
        assertEquals("脉数暂缺，按基线脉数估算", h.state.advice)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `negative wingspan fails`() {
        val h = host()
        resolve(h, -1, 4, 80)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative wing width fails`() {
        val h = host()
        resolve(h, 100, 4, -2)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `span zero takes precedence over vein illegal`() {
        val h = host()
        resolve(h, 0, -1, 80)
        assertEquals(BlankMark.SPAN_ZERO, h.state.matched)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `vein illegal takes precedence over width zero`() {
        val h = host()
        resolve(h, 100, -1, 0)
        assertEquals(BlankMark.VEIN_ILLEGAL, h.state.matched)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `empty counters accumulate across resolves`() {
        val h = host()
        resolve(h, 0, 4, 80)
        resolve(h, 100, -1, 80)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.spanZeroCount)
        assertEquals(1, h.stats.veinIllegalCount)
        assertEquals(0, h.stats.widthZeroCount)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        resolve(h, 100, 4, 80)
        h.dispatch(BlankEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(0, h.state.wingspan)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        resolve(h, 100, 4, 80)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
    }

    @Test
    fun `failed resolve keeps previous valid copy`() {
        val h = host()
        resolve(h, 100, 4, 80)
        resolve(h, -1, 4, 80)
        assertEquals("butterblank-ready", h.state.copyKey)
        assertEquals(100, h.state.wingspan)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        resolve(h, 120, 6, 90)
        assertEquals(120, h.state.wingspan)
        assertEquals(6, h.state.veinCount)
        assertEquals(90, h.state.wingWidth)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        resolve(h, 100, 4, 80)
        resolve(h, 100, 0, 80)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
