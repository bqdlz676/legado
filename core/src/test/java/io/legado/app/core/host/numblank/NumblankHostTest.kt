package io.legado.app.core.host.numblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态判定单测：逐条对照派单判据，断言文案键、建议与四态归类均为具体值——
 * 改坏优先级或键名口径即变红。
 */
class NumblankHostTest {

    private fun host() = NumblankHost()
    private val emptyNumber: Int = Int.MIN_VALUE

    @Test
    fun `valid registration ready with blank copy`() {
        val h = host()
        val s = h.inspect(7, 3, 20, 1L)
        assertEquals(BlankKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `number empty returns number copy key`() {
        val h = host()
        val s = h.inspect(emptyNumber, 3, 20, 1L)
        assertEquals(BlankKind.NumberEmpty, s.kind)
        assertEquals("num.blank.number", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `digit zero returns digits copy key`() {
        val h = host()
        val s = h.inspect(7, 0, 20, 1L)
        assertEquals(BlankKind.DigitZero, s.kind)
        assertEquals("num.blank.digits", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `size zero returns size copy key`() {
        val h = host()
        val s = h.inspect(7, 3, 0, 1L)
        assertEquals(BlankKind.SizeInvalid, s.kind)
        assertEquals("num.blank.size", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `negative size treated as invalid size`() {
        val h = host()
        val s = h.inspect(7, 3, -2, 1L)
        assertEquals(BlankKind.SizeInvalid, s.kind)
        assertEquals("num.blank.size", s.copyKey)
    }

    @Test
    fun `negative digit count rejected as failed`() {
        val h = host()
        val s = h.inspect(7, -1, 20, 1L)
        assertEquals("digit count invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
        // 依生产件 KDoc：快照计数为 Int，时间戳保留 Long。
        assertEquals(1, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `number empty wins over digit zero`() {
        val h = host()
        val s = h.inspect(emptyNumber, 0, 20, 1L)
        assertEquals(BlankKind.NumberEmpty, s.kind)
        assertEquals("num.blank.number", s.copyKey)
    }

    @Test
    fun `number empty wins over bad size`() {
        val h = host()
        val s = h.inspect(emptyNumber, 3, 0, 1L)
        assertEquals(BlankKind.NumberEmpty, s.kind)
    }

    @Test
    fun `digit zero wins over bad size`() {
        val h = host()
        val s = h.inspect(7, 0, 0, 1L)
        assertEquals(BlankKind.DigitZero, s.kind)
        assertEquals("num.blank.digits", s.copyKey)
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.inspect(7, 3, 20, 1L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `positive fields ready again`() {
        val h = host()
        h.inspect(emptyNumber, 3, 20, 1L)
        val s = h.inspect(12, 4, 18, 1L)
        assertEquals(BlankKind.None, s.kind)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `number empty suggestion text concrete`() {
        val h = host()
        val s = h.inspect(emptyNumber, 2, 16, 1L)
        assertEquals("请在藏书登记处补录编号后再烫印", s.suggestion)
    }

    @Test
    fun `digit zero suggestion text concrete`() {
        val h = host()
        val s = h.inspect(9, 0, 16, 1L)
        assertEquals("按编号实际位数重算版心宽度", s.suggestion)
    }

    @Test
    fun `size invalid suggestion text concrete`() {
        val h = host()
        val s = h.inspect(9, 3, -1, 1L)
        assertEquals("恢复默认字号后再排版", s.suggestion)
    }

    @Test
    fun `stats inspect and blank counters and stamp`() {
        val h = host()
        h.inspect(7, 3, 20, 1700000000001L)
        h.inspect(emptyNumber, 3, 20, 1700000000002L)
        h.inspect(7, 0, 20, 1700000000003L)
        h.inspect(7, 3, 0, 1700000000004L)
        h.inspect(7, -1, 20, 1700000000005L)
        val snap = h.stats().snapshot()
        assertEquals(5, snap["inspected"])
        assertEquals(1, snap["blankNumber"])
        assertEquals(1, snap["blankDigits"])
        assertEquals(1, snap["blankSize"])
        assertEquals(1, snap["invalid"])
        assertEquals(1700000000005L, snap["lastStamp"])
    }
}
