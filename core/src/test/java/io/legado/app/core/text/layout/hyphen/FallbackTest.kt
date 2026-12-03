package io.legado.app.core.text.layout.hyphen

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [Fallback] 整词下沉单测：宽度足够标 fits 返原词；超宽返空串标 sink（不硬切、不省略号）；
 * 可用宽 ≤0 判 invalid。
 */
class FallbackTest {

    private val charWidth = 10.0
    private val spec = Rule.Spec()

    /** ⑩a：可用宽 ≥ 全词宽标 fits，原词返回。 */
    @Test
    fun `enough width fits original word`() {
        val word = "book"
        val out = Fallback.fallback(word, availWidthPx = 40.0, charWidthPx = charWidth, spec)
        assertEquals(Fallback.Result.FITS, out.status)
        assertEquals(word, out.word)
    }

    /** ⑩b：无合法断点且超宽时返空串标 sink：整词下沉，不硬切、不截断成省略号。 */
    @Test
    fun `over wide word sinks as empty string`() {
        val word = "book"
        val out = Fallback.fallback(word, availWidthPx = 39.0, charWidthPx = charWidth, spec)
        assertEquals(Fallback.Result.SINK, out.status)
        assertEquals("", out.word)
    }

    /** ⑩c：可用宽 ≤0 判 invalid，原词保留不下沉。 */
    @Test
    fun `non positive width verdict invalid`() {
        val word = "book"
        assertEquals(Fallback.Result.INVALID, Fallback.fallback(word, 0.0, charWidth, spec).status)
        assertEquals(word, Fallback.fallback(word, 0.0, charWidth, spec).word)
        assertEquals(Fallback.Result.INVALID, Fallback.fallback(word, -5.0, charWidth, spec).status)
    }
}
