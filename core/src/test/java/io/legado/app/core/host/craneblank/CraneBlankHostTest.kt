package io.legado.app.core.host.craneblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 鹤纹空态收口纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CraneBlankHostTest {

    private fun host() = CraneBlankHost()

    @Test
    fun `initial state none with empty keys`() {
        val h = host()
        assertEquals(BlankKind.NONE, h.state.blankKind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
        assertEquals(CraneBlankStage.Empty, h.stage)
        assertEquals(CraneBlankMark.NONE, h.lastMark)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `wingspan zero resolves to empty copy keys`() {
        val h = host()
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 11L))
        assertEquals(BlankKind.WINGSPAN_ZERO, h.state.blankKind)
        assertEquals("craneblank-wingspan-zero", h.state.copyKey)
        assertEquals("craneblank-advice-wingspan", h.state.advice)
        assertEquals(CraneBlankMark.WINGSPAN_ZERO, h.lastMark)
        assertEquals(CraneBlankStage.Empty, h.stage)
        assertEquals(11L, h.state.nowMs)
    }

    @Test
    fun `feather illegal resolves to failed copy keys`() {
        val h = host()
        h.dispatch(CraneBlankEvent.FeatherIllegal(nowMs = 22L))
        assertEquals(BlankKind.FEATHER_ILLEGAL, h.state.blankKind)
        assertEquals("craneblank-feather-illegal", h.state.copyKey)
        assertEquals("craneblank-advice-feather", h.state.advice)
        assertEquals(CraneBlankMark.FEATHER_ILLEGAL, h.lastMark)
        assertEquals(CraneBlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(22L, h.state.nowMs)
    }

    @Test
    fun `neck zero resolves to empty copy keys`() {
        val h = host()
        h.dispatch(CraneBlankEvent.NeckZero(nowMs = 33L))
        assertEquals(BlankKind.NECK_ZERO, h.state.blankKind)
        assertEquals("craneblank-neck-zero", h.state.copyKey)
        assertEquals("craneblank-advice-neck", h.state.advice)
        assertEquals(CraneBlankMark.NECK_ZERO, h.lastMark)
        assertEquals(CraneBlankStage.Empty, h.stage)
        assertEquals(33L, h.state.nowMs)
    }

    @Test
    fun `wingspan zero counters accumulate`() {
        val h = host()
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 0L))
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.wingspanZeroCount)
        assertEquals(0, h.stats.featherIllegalCount)
        assertEquals(0, h.stats.neckZeroCount)
    }

    @Test
    fun `feather illegal counters accumulate`() {
        val h = host()
        h.dispatch(CraneBlankEvent.FeatherIllegal(nowMs = 0L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.featherIllegalCount)
        assertEquals(0, h.stats.wingspanZeroCount)
        assertEquals(0, h.stats.neckZeroCount)
    }

    @Test
    fun `neck zero counters accumulate`() {
        val h = host()
        h.dispatch(CraneBlankEvent.NeckZero(nowMs = 0L))
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.neckZeroCount)
        assertEquals(0, h.stats.wingspanZeroCount)
        assertEquals(0, h.stats.featherIllegalCount)
    }

    @Test
    fun `reset clears result and restores none`() {
        val h = host()
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 0L))
        h.dispatch(CraneBlankEvent.Reset)
        assertEquals(BlankKind.NONE, h.state.blankKind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
        assertEquals(CraneBlankStage.Empty, h.stage)
        assertEquals(CraneBlankMark.NONE, h.lastMark)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(CraneBlankEvent.NeckZero(nowMs = 0L))
        h.dispatch(CraneBlankEvent.Reset)
        assertEquals(1, h.stats.neckZeroCount)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 0L))
        h.dispatch(CraneBlankEvent.FeatherIllegal(nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["wingspanZeroCount"])
        assertEquals(1, snap["featherIllegalCount"])
        assertEquals(0, snap["neckZeroCount"])
    }

    @Test
    fun `latest event overwrites previous result`() {
        val h = host()
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 0L))
        h.dispatch(CraneBlankEvent.NeckZero(nowMs = 5L))
        assertEquals(BlankKind.NECK_ZERO, h.state.blankKind)
        assertEquals("craneblank-neck-zero", h.state.copyKey)
        assertEquals(CraneBlankStage.Empty, h.stage)
    }

    @Test
    fun `nowMs passes through unchanged`() {
        val h = host()
        h.dispatch(CraneBlankEvent.FeatherIllegal(nowMs = 9876543210L))
        assertEquals(9876543210L, h.state.nowMs)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 0L))
        h.dispatch(CraneBlankEvent.NeckZero(nowMs = 0L))
        h.dispatch(CraneBlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `wingspan hint mirrors copy key`() {
        val h = host()
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 0L))
        assertEquals(h.state.copyKey, h.lastHint)
    }

    @Test
    fun `zero states keep reason code zero`() {
        val h = host()
        h.dispatch(CraneBlankEvent.NeckZero(nowMs = 0L))
        assertEquals(0, h.reasonCode)
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 0L))
        assertEquals(0, h.reasonCode)
    }

    @Test
    fun `empty event after illegal transitions out of failed`() {
        val h = host()
        h.dispatch(CraneBlankEvent.FeatherIllegal(nowMs = 0L))
        assertEquals(CraneBlankStage.Failed, h.stage)
        h.dispatch(CraneBlankEvent.WingspanZero(nowMs = 7L))
        assertEquals(BlankKind.WINGSPAN_ZERO, h.state.blankKind)
        assertEquals(CraneBlankStage.Empty, h.stage)
    }
}
