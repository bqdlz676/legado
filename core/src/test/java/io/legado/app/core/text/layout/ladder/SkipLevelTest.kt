package io.legado.app.core.text.layout.ladder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跳级补位单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑥有卷到节插入占位标 filled；⑦占位层无装饰线；⑧跳级跨度超上限标 jumped。
 */
class SkipLevelTest {

    @Test
    fun `卷直落到节补入篇与章两层占位`() {
        // 改坏：缺档未补、占位未标 filled，即红。
        val resolution = SkipLevel.resolve(
            actual = HeadingLevel.SECTION,
            expected = HeadingLevel.VOLUME,
        )
        assertEquals(2, resolution.filledCount)
        assertEquals(listOf(HeadingLevel.BOOK, HeadingLevel.CHAPTER, HeadingLevel.SECTION),
            resolution.chain.map { it.level })

        val placeholders = resolution.chain.filter { it.filled }
        assertEquals(2, placeholders.size)
        assertTrue(placeholders.all { it.level == HeadingLevel.BOOK || it.level == HeadingLevel.CHAPTER })
    }

    @Test
    fun `占位层不产装饰线，真实标题带线`() {
        // 改坏：占位层误带装饰线，即红。
        val resolution = SkipLevel.resolve(
            actual = HeadingLevel.SECTION,
            expected = HeadingLevel.VOLUME,
        )
        assertTrue(resolution.chain[0].filled)
        assertFalse(resolution.chain[0].hasRule)
        assertTrue(resolution.chain[1].filled)
        assertFalse(resolution.chain[1].hasRule)

        val real = resolution.chain.last()
        assertFalse(real.filled)
        assertTrue(real.hasRule)
    }

    @Test
    fun `跳级跨度超上限标 jumped，邻级不标`() {
        // 改坏：超跨度未标 jumped，或邻级误标，即红。
        val wide = SkipLevel.resolve(
            actual = HeadingLevel.SECTION,
            expected = HeadingLevel.VOLUME,
            maxSkip = 2,
        )
        assertTrue(wide.jumped)

        val neighbor = SkipLevel.resolve(
            actual = HeadingLevel.BOOK,
            expected = HeadingLevel.VOLUME,
            maxSkip = 2,
        )
        assertFalse(neighbor.jumped)
        assertEquals(0, neighbor.filledCount)
    }
}
