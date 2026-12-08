package io.legado.app.core.headinglevel

import io.legado.app.core.headinglevel.style.HeadingFallback
import io.legado.app.core.headinglevel.style.HeadingSpacing
import io.legado.app.core.headinglevel.style.HeadingStyle
import io.legado.app.core.headinglevel.style.HeadingStyleMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// style 子包验收：四档预设值、越界夹紧、空表兜底、非空保留、上留白非负且浅层级更大
class HeadingStyleMapTest {

    @Test
    fun `一档预设字号比与字距`() {
        val s = HeadingStyleMap.of(1)
        assertEquals(1.30f, s.sizeRatio, 0.0001f)
        assertEquals(0.06f, s.letterSpacing, 0.0001f)
    }

    @Test
    fun `二档预设字号比与字距`() {
        val s = HeadingStyleMap.of(2)
        assertEquals(1.18f, s.sizeRatio, 0.0001f)
        assertEquals(0.04f, s.letterSpacing, 0.0001f)
    }

    @Test
    fun `三档预设字号比与字距`() {
        val s = HeadingStyleMap.of(3)
        assertEquals(1.10f, s.sizeRatio, 0.0001f)
        assertEquals(0.02f, s.letterSpacing, 0.0001f)
    }

    @Test
    fun `四档预设字号比与字距`() {
        val s = HeadingStyleMap.of(4)
        assertEquals(1.00f, s.sizeRatio, 0.0001f)
        assertEquals(0.00f, s.letterSpacing, 0.0001f)
    }

    @Test
    fun `越界向下夹紧一档`() {
        val s = HeadingStyleMap.of(0)
        assertEquals(1, s.level)
        assertEquals(1.30f, s.sizeRatio, 0.0001f)
    }

    @Test
    fun `越界向上夹紧四档`() {
        val s = HeadingStyleMap.of(9)
        assertEquals(4, s.level)
        assertEquals(1.00f, s.sizeRatio, 0.0001f)
    }

    @Test
    fun `空表兜底一条一级样式`() {
        val list = HeadingFallback.ensure(emptyList())
        assertEquals(1, list.size)
        assertEquals(1, list[0].level)
    }

    @Test
    fun `非空表原样保留`() {
        val list = listOf(HeadingStyle(2, 1.18f, 0.04f, true))
        assertEquals(1, HeadingFallback.ensure(list).size)
    }

    @Test
    fun `上留白恒非负且浅层级更大`() {
        for (level in 1..4) {
            assertTrue(HeadingSpacing.above(HeadingStyleMap.of(level)) >= 0)
        }
        assertTrue(
            HeadingSpacing.above(HeadingStyleMap.of(1)) >
                HeadingSpacing.above(HeadingStyleMap.of(4))
        )
    }
}
