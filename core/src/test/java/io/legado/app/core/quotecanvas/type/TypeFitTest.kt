package io.legado.app.core.quotecanvas.type

import io.legado.app.core.quotecanvas.canvas.QuoteCanvas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

/**
 * 字号反解测试：覆盖字号夹紧区间、行数 3..8、行高=字号×1.5、兜底有效。
 * 仅用 JUnit Assert；画布为纯数值对象。
 */
class TypeFitTest {

    private fun canvas() = QuoteCanvas(width = 1080, height = 1920, padding = 65)

    @Test
    fun `反解字号落在 18 到 64 夹紧区间`() {
        val spec = TypeFit.fit(canvas(), 60)
        assertTrue(spec.size >= 18f)
        assertTrue(spec.size <= 64f)
    }

    @Test
    fun `反解每行字数至少为 1 且行高为正`() {
        val spec = TypeFit.fit(canvas(), 60)
        assertTrue(spec.charsPerLine >= 1)
        assertTrue(spec.lineHeight > 0f)
    }

    @Test
    fun `常规字数反解行数落在 3 到 8 行`() {
        val spec = TypeFit.fit(canvas(), 60)
        val lines = ceil(60f / spec.charsPerLine).toInt().coerceAtLeast(1)
        assertTrue(lines >= 3)
        assertTrue(lines <= 8)
    }

    @Test
    fun `行高恒等于字号乘 1_5`() {
        val spec = TypeFit.fit(canvas(), 60)
        assertEquals(spec.size * 1.5f, spec.lineHeight, 1e-4f)
    }

    @Test
    fun `超长字数反解不崩溃且规格仍有效`() {
        val spec = TypeFit.fit(canvas(), 600)
        assertTrue(spec.size in 18f..64f)
        assertTrue(spec.charsPerLine >= 1)
        assertTrue(spec.lineHeight > 0f)
    }

    @Test
    fun `极窄画布反解仍返回有效规格`() {
        val tiny = QuoteCanvas(width = 320, height = 480, padding = 20)
        val spec = TypeFit.fit(tiny, 40)
        assertTrue(spec.size in 18f..64f)
        assertTrue(spec.charsPerLine >= 1)
    }

    @Test
    fun `兜底规格恒返回有效值`() {
        val spec = TypeFallback.default(20)
        assertEquals(32f, spec.size, 1e-6f)
        assertEquals(48f, spec.lineHeight, 1e-6f)
        assertEquals(20, spec.charsPerLine)
    }

    @Test
    fun `兜底每行字数非正时退化为 1`() {
        val spec = TypeFallback.default(0)
        assertEquals(1, spec.charsPerLine)
        assertTrue(spec.size > 0f)
    }

    @Test
    fun `夹紧把低于下限的字号抬到下限并重算行高`() {
        val raw = TypeSpec(size = 10f, lineHeight = 15f, charsPerLine = 30)
        val clamped = TypeClamp.apply(raw)
        assertEquals(18f, clamped.size, 1e-6f)
        assertEquals(27f, clamped.lineHeight, 1e-6f)
    }

    @Test
    fun `夹紧把高于上限的字号压到上限并重算行高`() {
        val raw = TypeSpec(size = 80f, lineHeight = 120f, charsPerLine = 10)
        val clamped = TypeClamp.apply(raw)
        assertEquals(64f, clamped.size, 1e-6f)
        assertEquals(96f, clamped.lineHeight, 1e-6f)
    }

    @Test
    fun `夹紧不改动每行字数`() {
        val raw = TypeSpec(size = 40f, lineHeight = 60f, charsPerLine = 24)
        val clamped = TypeClamp.apply(raw)
        assertEquals(raw.charsPerLine, clamped.charsPerLine)
    }

    @Test
    fun `夹紧后行高仍等于字号乘 1_5`() {
        val raw = TypeSpec(size = 5f, lineHeight = 8f, charsPerLine = 40)
        val clamped = TypeClamp.apply(raw)
        assertEquals(clamped.size * 1.5f, clamped.lineHeight, 1e-4f)
    }
}
