package io.legado.app.core.host.texttransform

import io.legado.app.core.host.texttransform.TextTransformEvent
import io.legado.app.core.host.texttransform.TextTransformHost
import io.legado.app.core.host.texttransform.TextTransformMark
import io.legado.app.core.host.texttransform.TextTransformStage
import io.legado.app.core.host.texttransform.TransformKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文本变换面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TextTransformHostTest {

    private fun hostWith(text: String): TextTransformHost {
        val h = TextTransformHost()
        h.dispatch(TextTransformEvent.Load(text))
        return h
    }

    @Test
    fun `load nonempty text reaches ready stage`() {
        val h = hostWith("读书")
        assertEquals(TextTransformStage.Ready, h.stage)
        assertEquals("读书", h.state.original)
    }

    @Test
    fun `load empty text reaches empty stage`() {
        val h = TextTransformHost()
        h.dispatch(TextTransformEvent.Load(""))
        assertEquals(TextTransformStage.Empty, h.stage)
    }

    @Test
    fun `traditional maps known simplified chars`() {
        val h = hostWith("读书们")
        h.dispatch(TextTransformEvent.Apply(TransformKind.TRADITIONAL))
        assertEquals("讀書們", h.state.current)
    }

    @Test
    fun `simplified maps known traditional chars back`() {
        val h = hostWith("讀書們")
        h.dispatch(TextTransformEvent.Apply(TransformKind.SIMPLIFIED))
        assertEquals("读书们", h.state.current)
    }

    @Test
    fun `unmapped chars are preserved as-is`() {
        val h = hostWith("山水")
        h.dispatch(TextTransformEvent.Apply(TransformKind.TRADITIONAL))
        assertEquals("山水", h.state.current)
    }

    @Test
    fun `second same kind apply is idempotent and not pushed`() {
        val h = hostWith("读书")
        h.dispatch(TextTransformEvent.Apply(TransformKind.TRADITIONAL))
        h.dispatch(TextTransformEvent.Apply(TransformKind.TRADITIONAL))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.state.applied.size)
        assertEquals(TextTransformMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `undo reverts one step`() {
        val h = hostWith("读书")
        h.dispatch(TextTransformEvent.Apply(TransformKind.TRADITIONAL))
        h.dispatch(TextTransformEvent.Undo)
        assertEquals("读书", h.state.current)
        assertTrue(h.state.applied.isEmpty())
    }

    @Test
    fun `undo on empty stack counts rejected`() {
        val h = hostWith("读书")
        h.dispatch(TextTransformEvent.Undo)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TextTransformMark.REJECTED, h.lastMark)
    }

    @Test
    fun `fullwidth converts printable ascii only`() {
        val h = hostWith("Ab1!")
        h.dispatch(TextTransformEvent.Apply(TransformKind.FULLWIDTH))
        assertEquals("Ａｂ１！", h.state.current)
    }

    @Test
    fun `halfwidth converts fullwidth back`() {
        val h = hostWith("Ａｂ１！")
        h.dispatch(TextTransformEvent.Apply(TransformKind.HALFWIDTH))
        assertEquals("Ab1!", h.state.current)
    }

    @Test
    fun `upper and lower swap case`() {
        val h = hostWith("abc")
        h.dispatch(TextTransformEvent.Apply(TransformKind.UPPER))
        assertEquals("ABC", h.state.current)
        h.dispatch(TextTransformEvent.Apply(TransformKind.LOWER))
        assertEquals("abc", h.state.current)
    }

    @Test
    fun `load clears applied transform stack`() {
        val h = hostWith("读书")
        h.dispatch(TextTransformEvent.Apply(TransformKind.TRADITIONAL))
        h.dispatch(TextTransformEvent.Load("新的文本"))
        assertTrue(h.state.applied.isEmpty())
        assertEquals("新的文本", h.state.current)
    }

    @Test
    fun `unmapped cjk marks degraded and counts missed`() {
        val h = hostWith("你好")
        h.dispatch(TextTransformEvent.Apply(TransformKind.TRADITIONAL))
        assertEquals(2, h.stats.missedCount)
        assertEquals(TextTransformStage.Degraded, h.stage)
        assertEquals(TextTransformMark.MISS, h.lastMark)
    }

    @Test
    fun `reset clears original and stacks`() {
        val h = hostWith("读书")
        h.dispatch(TextTransformEvent.Apply(TransformKind.UPPER))
        h.dispatch(TextTransformEvent.Reset)
        assertEquals(TextTransformStage.Empty, h.stage)
        assertTrue(h.state.current.isEmpty())
        assertTrue(h.state.applied.isEmpty())
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = hostWith("读书")
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["idempotentCount"])
        assertEquals(0, snap["missedCount"])
    }
}
