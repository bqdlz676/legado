package io.legado.app.ui2.typo.metric

import io.legado.app.ui2.skin.spec.BuiltinSkins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeScaleTest {

    private val spec = BuiltinSkins.silkInkGold

    private fun metrics(kind: TypeKind) = typeFor(kind, spec)

    @Test
    fun `title is largest kind`() {
        assertTrue(metrics(TypeKind.Title).fontSizeSp > metrics(TypeKind.Body).fontSizeSp)
    }

    @Test
    fun `body is larger than caption`() {
        assertTrue(metrics(TypeKind.Body).fontSizeSp > metrics(TypeKind.Caption).fontSizeSp)
    }

    @Test
    fun `caption is larger than annotation`() {
        assertTrue(metrics(TypeKind.Caption).fontSizeSp > metrics(TypeKind.Annotation).fontSizeSp)
    }

    @Test
    fun `annotation is larger than rubric`() {
        assertTrue(metrics(TypeKind.Annotation).fontSizeSp > metrics(TypeKind.Rubric).fontSizeSp)
    }

    @Test
    fun `five kinds are strictly monotonic descending`() {
        val sizes = TypeKind.entries.map { metrics(it).fontSizeSp }
        for (i in 0 until sizes.size - 1) {
            assertTrue(sizes[i] > sizes[i + 1])
        }
    }

    @Test
    fun `line height multiplier stays above one`() {
        TypeKind.entries.forEach {
            assertTrue(metrics(it).lineHeightMultiplier > 1f)
        }
    }

    @Test
    fun `letter spacing comes from skin`() {
        TypeKind.entries.forEach {
            assertEquals(spec.type.letterSpacing, metrics(it).letterSpacingEm, 1e-4f)
        }
    }

    @Test
    fun `toPx fontSize scales linearly with density`() {
        val m = metrics(TypeKind.Body)
        assertEquals(m.toPx(1f).fontSizePx * 2f, m.toPx(2f).fontSizePx, 1e-4f)
    }

    @Test
    fun `line height px equals fontSize px times multiplier`() {
        val m = metrics(TypeKind.Body)
        val px = m.toPx(2f)
        assertEquals(px.fontSizePx * m.lineHeightMultiplier, px.lineHeightPx, 1e-4f)
    }

    @Test
    fun `indent px equals fontSize px times indent em`() {
        val m = metrics(TypeKind.Body)
        val px = m.toPx(2f)
        assertEquals(px.fontSizePx * m.paragraphIndentEm, px.indentPx, 1e-4f)
    }

    @Test
    fun `margin px equals dp times density`() {
        val m = metrics(TypeKind.Body)
        val px = m.toPx(2f)
        assertEquals(m.marginHorizontalDp * 2f, px.marginPx, 1e-4f)
    }

    @Test
    fun `body indents two em while other kinds do not`() {
        assertEquals(2f, metrics(TypeKind.Body).paragraphIndentEm, 1e-4f)
        TypeKind.entries.filterNot { it == TypeKind.Body }.forEach {
            assertEquals(0f, metrics(it).paragraphIndentEm, 1e-4f)
        }
    }

    @Test
    fun `font scaled to one point six does not overflow`() {
        // const 只允许用于顶层/对象成员，局部变量必须用 val（CI: Modifier 'const' is not applicable to 'local variable'）
        val density = 2f
        val big = spec.copy(type = spec.type.copy(scale = 1.6f))
        TypeKind.entries.forEach { kind ->
            val px = typeFor(kind, big).toPx(density)
            assertTrue(px.lineHeightPx > px.fontSizePx)
            assertTrue(px.fontSizePx < 100f)
            assertTrue(px.indentPx >= 0f)
            assertTrue(px.marginPx >= 0f)
        }
    }

    @Test
    fun `out of range scale is clamped to ceiling`() {
        val over = spec.copy(type = spec.type.copy(scale = 3f))
        assertEquals(18f * 1.6f, typeFor(TypeKind.Title, over).fontSizeSp, 1e-4f)
    }
}
