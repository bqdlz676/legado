package io.legado.app.core.host.readingsignature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 页序签名单测：断言均为具体值，覆盖正例 / 边界 / 非法三类。 */
class ReadingsignatureHostTest {

    private fun enter(h: ReadingsignatureHost, chapter: Int, offset: Int) {
        h.dispatch(SignatureEvent.EnterPage(chapter, offset, nowMs = 1000L))
    }

    @Test
    fun `positive first page lands ready with unknown direction`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        assertEquals(ReadingsignatureStage.Ready, h.stage)
        assertEquals(FlipDirection.Unknown, h.state.direction)
        assertEquals(0, h.state.current?.seq)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `positive next chapter reads forward and cross chapter`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        enter(h, 1, 0)
        assertEquals(FlipDirection.Forward, h.state.direction)
        assertTrue(h.state.crossChapter)
        assertEquals(1, h.stats.crossChapterCount)
        assertEquals(1, h.stats.forwardCount)
    }

    @Test
    fun `positive later page same chapter reads forward`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        enter(h, 0, 2)
        assertEquals(FlipDirection.Forward, h.state.direction)
        assertFalse(h.state.crossChapter)
        assertEquals(1, h.stats.forwardCount)
    }

    @Test
    fun `positive earlier page reads backward`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 3)
        enter(h, 0, 1)
        assertEquals(FlipDirection.Backward, h.state.direction)
        assertEquals(1, h.stats.backwardCount)
    }

    @Test
    fun `boundary same page stays none`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        enter(h, 0, 0)
        assertEquals(FlipDirection.None, h.state.direction)
        assertFalse(h.state.cachedHit)
    }

    @Test
    fun `boundary revisit earlier page hits cache`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        enter(h, 0, 1)
        enter(h, 0, 0)
        assertTrue(h.state.cachedHit)
        assertEquals(1, h.stats.cachedCount)
    }

    @Test
    fun `history excludes current after two entries`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        enter(h, 0, 1)
        assertEquals(1, h.state.history.size)
        assertEquals(0, h.state.history.first().chapterIndex)
        assertEquals(0, h.state.history.first().pageOffset)
    }

    @Test
    fun `illegal negative chapter rejected keeps state`() {
        val h = ReadingsignatureHost()
        enter(h, -1, 0)
        assertEquals(SignatureMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertNull(h.state.current)
    }

    @Test
    fun `illegal replay cached miss rejected`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        h.dispatch(SignatureEvent.ReplayCached(3, 4, nowMs = 2000L))
        assertEquals(SignatureMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.current?.chapterIndex)
        assertEquals(0, h.state.current?.pageOffset)
    }

    @Test
    fun `replay cached hit restores cached page`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        enter(h, 0, 1)
        h.dispatch(SignatureEvent.ReplayCached(0, 0, nowMs = 3000L))
        assertTrue(h.state.cachedHit)
        assertEquals(1, h.stats.cachedCount)
        assertEquals(0, h.state.current?.chapterIndex)
    }

    @Test
    fun `reset clears history and current`() {
        val h = ReadingsignatureHost()
        enter(h, 0, 0)
        enter(h, 0, 1)
        h.dispatch(SignatureEvent.Reset)
        assertEquals(ReadingsignatureStage.Empty, h.stage)
        assertNull(h.state.current)
        assertTrue(h.state.history.isEmpty())
    }
}
