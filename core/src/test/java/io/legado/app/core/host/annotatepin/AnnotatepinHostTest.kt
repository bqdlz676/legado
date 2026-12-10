package io.legado.app.core.host.annotatepin

import io.legado.app.core.host.annotatepin.AnnotatepinHost
import io.legado.app.core.host.annotatepin.PinEvent
import io.legado.app.core.host.annotatepin.PinStage
import io.legado.app.core.host.annotatepin.PinVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标注定位单测：正例（段内命中行内位置）/ 边界（段首段尾、总长度界、空段）/
 * 非法（空正文、正文缺失、负偏移、超尾偏移）三类齐，断言均为具体值。
 */
class AnnotatepinHostTest {

    private fun host() = AnnotatepinHost()

    private val paragraphs = listOf("alpha", "beta", "gamma")

    @Test
    fun `locate first paragraph head`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 0))
        assertEquals(PinStage.Ready, h.stage)
        assertEquals(0, h.state.point.paragraphIndex)
        assertEquals(0, h.state.point.lineOffset)
    }

    @Test
    fun `locate inside first paragraph line offset`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 3))
        assertEquals(0, h.state.point.paragraphIndex)
        assertEquals(3, h.state.point.lineOffset)
    }

    @Test
    fun `locate second paragraph head`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 5))
        assertEquals(1, h.state.point.paragraphIndex)
        assertEquals(0, h.state.point.lineOffset)
    }

    @Test
    fun `locate second paragraph line offset`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 7))
        assertEquals(1, h.state.point.paragraphIndex)
        assertEquals(2, h.state.point.lineOffset)
    }

    @Test
    fun `locate third paragraph head`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 9))
        assertEquals(2, h.state.point.paragraphIndex)
        assertEquals(0, h.state.point.lineOffset)
    }

    @Test
    fun `locate third paragraph tail`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 13))
        assertEquals(2, h.state.point.paragraphIndex)
        assertEquals(4, h.state.point.lineOffset)
    }

    @Test
    fun `offset equal total length clamps to last paragraph tail`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 14))
        assertEquals(PinStage.Degraded, h.stage)
        assertEquals(PinVerdict.CLAMPED, h.lastMark)
        assertEquals(2, h.state.point.paragraphIndex)
        assertEquals(5, h.state.point.lineOffset)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `offset beyond tail clamps to last paragraph`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 100))
        assertEquals(2, h.state.point.paragraphIndex)
        assertEquals(5, h.state.point.lineOffset)
    }

    @Test
    fun `negative offset clamps to first paragraph head`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, -1))
        assertEquals(PinStage.Degraded, h.stage)
        assertEquals(0, h.state.point.paragraphIndex)
        assertEquals(0, h.state.point.lineOffset)
    }

    @Test
    fun `empty paragraph list settles empty`() {
        val h = host()
        h.dispatch(PinEvent.Locate(emptyList(), 0))
        assertEquals(PinStage.Empty, h.stage)
        assertEquals(0, h.state.paragraphCount)
        assertEquals(0, h.state.sourceLength)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(PinEvent.DataMissing("chapter body offline"))
        assertEquals(PinStage.Failed, h.stage)
        assertEquals("chapter body offline", h.reason)
        assertEquals(PinVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears point`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 7))
        h.dispatch(PinEvent.Reset)
        assertEquals(PinStage.Empty, h.stage)
        assertEquals(0, h.state.point.paragraphIndex)
        assertEquals(0, h.state.point.lineOffset)
    }

    @Test
    fun `blank middle paragraph consumes no offset`() {
        val h = host()
        h.dispatch(PinEvent.Locate(listOf("", "x"), 0))
        assertEquals(1, h.state.point.paragraphIndex)
        assertEquals(0, h.state.point.lineOffset)
    }

    @Test
    fun `single paragraph locate middle`() {
        val h = host()
        h.dispatch(PinEvent.Locate(listOf("abc"), 1))
        assertEquals(0, h.state.point.paragraphIndex)
        assertEquals(1, h.state.point.lineOffset)
        assertEquals(3, h.state.sourceLength)
    }

    @Test
    fun `stats record paragraph count and locate count`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 3))
        h.dispatch(PinEvent.Locate(listOf("x"), 0))
        assertEquals(2, h.stats.locateCount)
        assertEquals(4, h.stats.paragraphCount)
        assertTrue(h.stats.snapshot().containsKey("locateCount"))
    }

    @Test
    fun `reset after failed clears reason and point`() {
        val h = host()
        h.dispatch(PinEvent.DataMissing("offline"))
        h.dispatch(PinEvent.Reset)
        assertEquals(PinStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(PinVerdict.PLAIN, h.lastMark)
        assertEquals(0, h.state.point.paragraphIndex)
        assertEquals(0, h.state.point.lineOffset)
    }

    @Test
    fun `recover to ready after a clamped locate`() {
        val h = host()
        h.dispatch(PinEvent.Locate(paragraphs, 100))
        h.dispatch(PinEvent.Locate(paragraphs, 3))
        assertEquals(PinStage.Ready, h.stage)
        assertEquals(PinVerdict.PLAIN, h.lastMark)
        assertEquals(0, h.state.point.paragraphIndex)
        assertEquals(3, h.state.point.lineOffset)
    }

    @Test
    fun `empty locate keeps plain verdict and no reason`() {
        val h = host()
        h.dispatch(PinEvent.Locate(emptyList(), 0))
        assertEquals(PinStage.Empty, h.stage)
        assertEquals(PinVerdict.PLAIN, h.lastMark)
        assertEquals(null, h.reason)
    }
}
