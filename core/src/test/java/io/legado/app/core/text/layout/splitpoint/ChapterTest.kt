package io.legado.app.core.text.layout.splitpoint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章入参归一化单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①charCount <0 钳 0 标 clamped 且标 emptyChapter；②chapterIndex <0 判 invalid
 * 跳过。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ChapterTest {

    @Test
    fun `字数负值钳回 0 标 clamped 与 emptyChapter`() {
        // 改坏：负值漏钳 0，或钳了不标 clamped / emptyChapter，即红。
        val negative = Chapter.of(chapterIndex = 0, charCount = -5)
        assertEquals(0, negative.charCount)
        assertTrue(negative.clamped)
        assertTrue(negative.emptyChapter)
        assertTrue(negative.invalid)
    }

    @Test
    fun `序号负值判 invalid 并由切分层跳过`() {
        // 改坏：序号 <0 漏标 invalid，或 dropped 不置位，即红。
        val dropped = Chapter.of(chapterIndex = -1, charCount = 20)
        assertTrue(dropped.invalid)
        assertTrue(dropped.dropped)
    }

    @Test
    fun `字数原本为 0 是空章但不钳回`() {
        // 改坏：把原本 0 误标 clamped，或空章漏标 emptyChapter，即红。
        val zero = Chapter.of(chapterIndex = 2, charCount = 0)
        assertFalse(zero.clamped)
        assertTrue(zero.emptyChapter)
        assertFalse(zero.invalid)
    }
}
