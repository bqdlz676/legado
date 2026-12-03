package io.legado.app.core.text.layout.reflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReflowKeep] 切版位置保持、两条回落口径与顶行策略单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：段存在且精确行有效则锚不动；行失效回落段首页首标 fellBack；
 * 段缺失退章首标 chapterOnly；策略一只改行顶、策略二沿用旧行号并钳末行；同版式幂等。
 */
class ReflowKeepTest {

    @Test
    fun `字号变大后锚仍指同一段内同一字`() {
        // 红点：密度变化后锚被改段改字、或误标回落，锚/标记断言会红。
        val oldLayout = FakeLayout.computed(perPage = 20, lines = listOf(2, 2, 2)) { _, offset -> offset / 20 }
        val newLayout = FakeLayout.computed(perPage = 8, lines = listOf(5, 5, 5)) { _, offset -> offset / 4 }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 2, charOffsetInParagraph = 11)
        val oldLocator = Locator.locatorOf(anchor, oldLayout)

        val result = ReflowKeep.keep(oldLocator, oldLayout, newLayout, TopLinePolicy.KEEP_RELATIVE_LINE)

        assertEquals(anchor, result.anchor)
        assertFalse(result.fellBack)
        assertFalse(result.chapterOnly)
        assertTrue(result.locator.pageOrdinal != oldLocator.pageOrdinal)
    }

    @Test
    fun `锚所在段挪页且精确行失效时回落到段首页首并标 fellBack`() {
        // 红点：行失效仍给精确行、或回落标记漏掉，落点页/行与标记断言会红。
        val oldLayout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4, 4)) { _, offset -> offset / 10 }
        val newStartPage = mapOf(0 to 0, 1 to 5, 2 to 6)
        val newStartLine = mapOf(0 to 0, 1 to 2, 2 to 0)
        val newLayout = FakeLayout(perPage = 10, lines = listOf(2, 2, 2), newStartPage, newStartLine) { _, offset ->
            if (offset == 11) 5 else 0
        }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 1, charOffsetInParagraph = 11)
        val oldLocator = Locator.locatorOf(anchor, oldLayout)

        val result = ReflowKeep.keep(oldLocator, oldLayout, newLayout, TopLinePolicy.TOP_ALIGN)

        assertTrue(result.fellBack)
        assertFalse(result.chapterOnly)
        assertEquals(5, result.locator.pageOrdinal)
        assertEquals(0, result.locator.lineInPage)
        assertEquals(anchor, result.anchor)
    }

    @Test
    fun `找不到段落时退章首并标 chapterOnly`() {
        // 红点：段缺失仍按新表落点、或降级标记漏掉，页/行/锚断言会红。
        val oldLayout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4)) { _, offset -> offset / 10 }
        val newLayout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4)) { _, offset -> offset / 10 }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 99, charOffsetInParagraph = 3)
        val oldLocator = Locator.locatorOf(anchor, oldLayout)

        val result = ReflowKeep.keep(oldLocator, oldLayout, newLayout, TopLinePolicy.TOP_ALIGN)

        assertTrue(result.chapterOnly)
        assertFalse(result.fellBack)
        assertEquals(0, result.locator.pageOrdinal)
        assertEquals(0, result.locator.lineInPage)
        assertEquals(0, result.anchor.paragraphIndex)
        assertEquals(0, result.anchor.charOffsetInParagraph)
    }

    @Test
    fun `策略一把锚行顶到页首`() {
        // 红点：TOP_ALIGN 未清页内行号，lineInPage 断言会红。
        val layout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4)) { _, offset -> offset / 10 }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 1, charOffsetInParagraph = 7)
        val oldLocator = Locator(pageOrdinal = 3, lineInPage = 6, anchor = anchor)

        val result = ReflowKeep.keep(oldLocator, layout, layout, TopLinePolicy.TOP_ALIGN)

        assertEquals(0, result.locator.lineInPage)
    }

    @Test
    fun `策略二保持页内相对行位置并在超容量时钳末行`() {
        // 红点：KEEP_RELATIVE_LINE 改了旧行号、或超容量未钳末行，行号断言会红。
        val layout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4)) { _, offset -> offset / 10 }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 1, charOffsetInParagraph = 7)
        val oldLocator = Locator(pageOrdinal = 3, lineInPage = 4, anchor = anchor)

        val kept = ReflowKeep.keep(oldLocator, layout, layout, TopLinePolicy.KEEP_RELATIVE_LINE)
        assertEquals(4, kept.locator.lineInPage)

        val overflow = oldLocator.copy(lineInPage = 12)
        val clamped = ReflowKeep.keep(overflow, layout, layout, TopLinePolicy.KEEP_RELATIVE_LINE)
        assertEquals(9, clamped.locator.lineInPage)
    }

    @Test
    fun `两策略落点页码差可复算`() {
        // 红点：策略只应改行顶；两策略页序不一致、或页码差各自算不回，断言会红。
        val oldLayout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4, 4)) { _, offset -> offset / 10 }
        val newLayout = FakeLayout.computed(perPage = 8, lines = listOf(5, 5, 5)) { _, offset -> offset / 4 }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 1, charOffsetInParagraph = 7)
        val oldLocator = Locator(pageOrdinal = 2, lineInPage = 3, anchor = anchor)

        val top = ReflowKeep.keep(oldLocator, oldLayout, newLayout, TopLinePolicy.TOP_ALIGN)
        val kept = ReflowKeep.keep(oldLocator, oldLayout, newLayout, TopLinePolicy.KEEP_RELATIVE_LINE)

        assertEquals(top.locator.pageOrdinal, kept.locator.pageOrdinal)
        assertEquals(0, top.locator.pageOrdinal - kept.locator.pageOrdinal)
        val delta = top.locator.pageOrdinal - oldLocator.pageOrdinal
        assertEquals(delta, kept.locator.pageOrdinal - oldLocator.pageOrdinal)
    }

    @Test
    fun `同版式切换位置不变幂等`() {
        // 红点：同版式重算后位置漂移、或误记挪动/回落，位置与标记断言会红。
        val layout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4, 4)) { _, offset -> offset / 10 }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 2, charOffsetInParagraph = 11)
        val oldLocator = Locator.locatorOf(anchor, layout)

        val result = ReflowKeep.keep(oldLocator, layout, layout, TopLinePolicy.KEEP_RELATIVE_LINE)

        assertEquals(oldLocator, result.locator)
        assertFalse(result.fellBack)
        assertFalse(result.chapterOnly)
        assertEquals(0, result.movedPages)
    }
}
