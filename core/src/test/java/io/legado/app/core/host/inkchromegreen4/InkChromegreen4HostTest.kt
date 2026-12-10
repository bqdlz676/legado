package io.legado.app.core.host.inkchromegreen4

import io.legado.app.core.host.inkchromegreen4.Inkchromegreen4Event
import io.legado.app.core.host.inkchromegreen4.InkChromegreen4Host
import io.legado.app.core.host.inkchromegreen4.InkChromegreen4Mark
import io.legado.app.core.host.inkchromegreen4.InkChromegreen4Stage
import io.legado.app.core.host.inkchromegreen4.InkChromegreen4Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铬绿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkChromegreen4HostTest {

    @Test
    fun `fresh host starts empty with zero bottle and not speckled`() {
        val h = InkChromegreen4Host()
        assertEquals(InkChromegreen4Stage.Empty, h.stage)
        assertEquals(0f, h.state.bottle, 1e-6f)
        assertFalse(h.state.speckled)
    }

    @Test
    fun `set oxide lands ready with configured oxide`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        assertEquals(InkChromegreen4Stage.Ready, h.stage)
        assertEquals(9, h.state.spec.oxide)
    }

    @Test
    fun `nineteen oxide and full chrome computes full bottle`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(19))
        h.dispatch(Inkchromegreen4Event.SetChrome(1f))
        assertEquals(1f, h.state.bottle, 1e-6f)
        assertEquals(InkChromegreen4Stage.Degraded, h.stage)
    }

    @Test
    fun `zero oxide and zero chrome computes zero bottle`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(0))
        h.dispatch(Inkchromegreen4Event.SetChrome(0f))
        assertEquals(0f, h.state.bottle, 1e-6f)
    }

    @Test
    fun `eight oxide and half chrome computes baseline bottle`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(8))
        h.dispatch(Inkchromegreen4Event.SetChrome(0.5f))
        assertEquals(0.4526f, h.state.bottle, 1e-3f)
    }

    @Test
    fun `chrome ninety marks speckled and counts`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        h.dispatch(Inkchromegreen4Event.SetChrome(0.9f))
        assertTrue(h.state.speckled)
        assertEquals(1, h.stats.speckledCount)
        assertEquals(InkChromegreen4Mark.SPECKLED, h.lastMark)
        assertEquals(InkChromegreen4Stage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing oxide after speckled does not double count`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        h.dispatch(Inkchromegreen4Event.SetChrome(0.9f))
        assertEquals(1, h.stats.speckledCount)
        // 同态再发氧化份：花斑仍成立，氧化份事件只回读，计数不再增加。
        h.dispatch(Inkchromegreen4Event.SetOxide(12))
        assertTrue(h.state.speckled)
        assertEquals(1, h.stats.speckledCount)
    }

    @Test
    fun `chrome eighty six stays not speckled`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        h.dispatch(Inkchromegreen4Event.SetChrome(0.86f))
        assertFalse(h.state.speckled)
        assertEquals(0, h.stats.speckledCount)
    }

    @Test
    fun `oxide below zero and above nineteen both clamp`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(-3))
        assertEquals(0, h.state.spec.oxide)
        h.dispatch(Inkchromegreen4Event.SetOxide(20))
        assertEquals(19, h.state.spec.oxide)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkChromegreen4Stage.Degraded, h.stage)
    }

    @Test
    fun `chrome below zero and above one both clamp`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        h.dispatch(Inkchromegreen4Event.SetChrome(-0.2f))
        assertEquals(0f, h.state.spec.chromeRatio, 1e-6f)
        h.dispatch(Inkchromegreen4Event.SetChrome(1.3f))
        assertEquals(1f, h.state.spec.chromeRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting chrome before oxide stays empty and rejected`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetChrome(0.5f))
        assertEquals(InkChromegreen4Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(InkChromegreen4Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan chrome fails the host`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetChrome(Float.NaN))
        assertEquals(InkChromegreen4Stage.Failed, h.stage)
        assertEquals(InkChromegreen4Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite chrome fails the host`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetChrome(Float.POSITIVE_INFINITY))
        assertEquals(InkChromegreen4Stage.Failed, h.stage)
        assertEquals(InkChromegreen4Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetChrome(Float.NaN))
        h.dispatch(Inkchromegreen4Event.SetOxide(5))
        assertEquals(InkChromegreen4Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkChromegreen4Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical oxide is idempotent`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkChromegreen4Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated identical chrome is idempotent`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(9))
        h.dispatch(Inkchromegreen4Event.SetChrome(0.5f))
        h.dispatch(Inkchromegreen4Event.SetChrome(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.chromeRatio, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(20))
        h.dispatch(Inkchromegreen4Event.SetChrome(1.3f))
        h.dispatch(Inkchromegreen4Event.Reset)
        assertEquals(InkChromegreen4Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.oxide)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkChromegreen4Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `oxide only leaves bottle zero and speckled false under guard`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetOxide(19))
        assertEquals(InkChromegreen4Stage.Ready, h.stage)
        assertEquals(0f, h.state.bottle, 1e-6f)
        assertFalse(h.state.speckled)
    }

    @Test
    fun `failed reason names chrome field`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetChrome(Float.NaN))
        assertTrue(h.reason!!.contains("铬比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkChromegreen4Host()
        h.dispatch(Inkchromegreen4Event.SetChrome(Float.POSITIVE_INFINITY))
        h.dispatch(Inkchromegreen4Event.Reset)
        assertEquals(InkChromegreen4Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkChromegreen4Mark.PLAIN, h.lastMark)
    }
}
