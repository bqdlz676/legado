package io.legado.app.core.text.layout.reflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextAnchor] 钳制/比较与 [Locator] 双向映射单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：负分量钳零标 clamped；比较按章→段→偏移字典序；
 * 同版式下 锚→位置→锚 互逆；段跨页时行号累计回绕。
 */
class TextAnchorLocatorTest {

    @Test
    fun `同版式下位置与锚双向互逆`() {
        // 红点：locatorOf 丢锚、或 anchorOf 反推口径与锚不一致，互逆断言会红。
        val layout = FakeLayout.computed(perPage = 10, lines = listOf(4, 4, 4)) { _, offset -> offset / 10 }
        val anchor = TextAnchor.of(chapterIndex = 0, paragraphIndex = 1, charOffsetInParagraph = 7)
        val locator = Locator.locatorOf(anchor, layout)
        assertEquals(anchor, Locator.anchorOf(locator))
    }

    @Test
    fun `负分量钳零并标记 clamped`() {
        // 红点：负值未钳、或钳了不标 clamped，分量与标记断言会红。
        val clamped = TextAnchor.of(-3, -1, -2)
        assertEquals(0, clamped.chapterIndex)
        assertEquals(0, clamped.paragraphIndex)
        assertEquals(0, clamped.charOffsetInParagraph)
        assertTrue(clamped.clamped)
        val clean = TextAnchor.of(0, 1, 2)
        assertFalse(clean.clamped)
    }

    @Test
    fun `锚字典序比较章段偏移依次收敛`() {
        // 红点：比较次序错位或同锚非零，compareTo 断言会红。
        val earlier = TextAnchor.of(0, 1, 2)
        val sameParaLater = TextAnchor.of(0, 1, 3)
        val nextChapter = TextAnchor.of(1, 0, 0)
        assertTrue(earlier < sameParaLater)
        assertTrue(sameParaLater < nextChapter)
        assertEquals(0, earlier.compareTo(earlier))
    }

    @Test
    fun `段内行号跨页回绕到后续页`() {
        // 红点：跨页累计漏加段首行、或回绕页序算错，页/行断言会红。
        val layout = FakeLayout.computed(perPage = 10, lines = listOf(8, 6)) { _, offset -> offset / 3 }
        val anchor = TextAnchor.of(0, paragraphIndex = 1, charOffsetInParagraph = 12)
        val locator = Locator.locatorOf(anchor, layout)
        // 段 1 首行在页 0 第 8 行；段内行号 12/3=4；累计 12 行 → 页 1 第 2 行。
        assertEquals(1, locator.pageOrdinal)
        assertEquals(2, locator.lineInPage)
    }
}
