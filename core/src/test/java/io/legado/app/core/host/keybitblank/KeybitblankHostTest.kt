package io.legado.app.core.host.keybitblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空锁形制归注纯 JVM 单测：六种空态/越界各一条确定结论，禁 null、禁抛异常。
 */
class KeybitblankHostTest {

    private fun host() = KeybitblankHost()

    private fun inspect(
        h: KeybitblankHost,
        length: Double,
        width: Double,
        spring: Int,
        tooth: Int,
        nowMs: Long = 0L,
    ) {
        h.dispatch(BlankEvent.Inspect(bodyLength = length, bodyWidth = width, springCount = spring, toothCount = tooth, nowMs = nowMs))
    }

    @Test
    fun `initial state unresolved and empty`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `valid body resolves ready`() {
        val h = host()
        inspect(h, 60.0, 30.0, 4, 5)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("keybitblank-ready", h.state.messageKey)
        assertEquals("形制齐备", h.state.detectedCase)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `empty body reports empty body case`() {
        val h = host()
        inspect(h, 0.0, 0.0, 4, 5)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.EMPTY_BODY, h.state.reason)
        assertEquals("keybitblank-empty-body", h.state.messageKey)
        assertEquals("空锁体", h.state.detectedCase)
        assertEquals(BlankMark.EMPTY_BODY, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyBodyCount)
    }

    @Test
    fun `zero spring reports zero spring case`() {
        val h = host()
        inspect(h, 60.0, 30.0, 0, 5)
        assertEquals(BlankReason.ZERO_SPRING, h.state.reason)
        assertEquals("keybitblank-zero-spring", h.state.messageKey)
        assertEquals("零簧片", h.state.detectedCase)
        assertEquals(BlankMark.ZERO_SPRING, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.zeroSpringCount)
    }

    @Test
    fun `negative tooth reports negative tooth case`() {
        val h = host()
        inspect(h, 60.0, 30.0, 4, -2)
        assertEquals(BlankReason.NEGATIVE_TOOTH, h.state.reason)
        assertEquals("keybitblank-negative-tooth", h.state.messageKey)
        assertEquals("齿数为负", h.state.detectedCase)
        assertEquals(BlankMark.NEGATIVE_TOOTH, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.negativeToothCount)
    }

    @Test
    fun `nan length reports dim nan case`() {
        val h = host()
        inspect(h, Double.NaN, 30.0, 4, 5)
        assertEquals(BlankReason.DIM_NAN, h.state.reason)
        assertEquals("keybitblank-dim-nan", h.state.messageKey)
        assertEquals("尺寸为 NaN", h.state.detectedCase)
        assertEquals(BlankMark.DIM_NAN, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `nan width reports dim nan case`() {
        val h = host()
        inspect(h, 60.0, Double.NaN, 4, 5)
        assertEquals(BlankReason.DIM_NAN, h.state.reason)
        assertEquals(BlankMark.DIM_NAN, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `oversize length reports oversize case`() {
        val h = host()
        inspect(h, 600.0, 30.0, 4, 5)
        assertEquals(BlankReason.OVERSIZE, h.state.reason)
        assertEquals("keybitblank-oversize", h.state.messageKey)
        assertEquals("极巨超上限", h.state.detectedCase)
        assertEquals(BlankMark.OVERSIZE, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `oversize spring reports oversize case`() {
        val h = host()
        inspect(h, 60.0, 30.0, 80, 5)
        assertEquals(BlankReason.OVERSIZE, h.state.reason)
        assertEquals(BlankMark.OVERSIZE, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `undersize length reports undersize case`() {
        val h = host()
        inspect(h, 0.5, 30.0, 4, 5)
        assertEquals(BlankReason.UNDERSIZE, h.state.reason)
        assertEquals("keybitblank-undersize", h.state.messageKey)
        assertEquals("极微低于下限", h.state.detectedCase)
        assertEquals(BlankMark.UNDERSIZE, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.undersizeCount)
    }

    @Test
    fun `negative body dimension fails invalid`() {
        val h = host()
        inspect(h, -3.0, 30.0, 4, 5)
        assertFalse(h.state.resolved)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("keybitblank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `six blank cases all return non null resolution`() {
        val h = host()
        val cases = listOf(
            { inspect(h, 0.0, 0.0, 4, 5) },
            { inspect(h, 60.0, 30.0, 0, 5) },
            { inspect(h, 60.0, 30.0, 4, -2) },
            { inspect(h, Double.NaN, 30.0, 4, 5) },
            { inspect(h, 600.0, 30.0, 4, 5) },
            { inspect(h, 0.5, 30.0, 4, 5) },
        )
        cases.forEach { run ->
            run()
            assertNotNull(h.state)
            assertNotNull(h.state.messageKey)
            assertNotNull(h.state.adviceKey)
            assertNotNull(h.state.detectedCase)
            assertNotNull(h.lastHint)
        }
    }

    @Test
    fun `repeat same input stays idempotent`() {
        val h = host()
        inspect(h, 60.0, 30.0, 4, 5)
        val first = h.state.reason
        inspect(h, 60.0, 30.0, 4, 5)
        assertEquals(first, h.state.reason)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 60.0, 30.0, 4, 5)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 60.0, 30.0, 4, 5)
        inspect(h, Double.NaN, 30.0, 4, 5)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["nanCount"])
        assertEquals(0, snap["emptyBodyCount"])
        assertEquals(0, snap["zeroSpringCount"])
        assertEquals(0, snap["negativeToothCount"])
        assertEquals(0, snap["oversizeCount"])
        assertEquals(0, snap["undersizeCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `negative spring falls invalid failed stage`() {
        val h = host()
        inspect(h, 60.0, 30.0, -1, 5)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `overlimit tooth reports oversize case`() {
        val h = host()
        inspect(h, 60.0, 30.0, 4, 40)
        assertEquals(BlankReason.OVERSIZE, h.state.reason)
    }

    @Test
    fun `reset keeps accumulated nan count`() {
        val h = host()
        inspect(h, Double.NaN, 30.0, 4, 5)
        h.dispatch(BlankEvent.Reset)
        assertEquals(1, h.stats.nanCount)
    }
}
