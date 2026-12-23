package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节结构边界纯判定器单测（纯 JVM，离线可跑）。
 *
 * 覆盖三类出口：空章、超长行、图片占位计数；图片与长行可同时成立，互不覆盖。
 */
class ReaderBoundaryStateTest {

    @Test
    fun `章未就绪归未就绪安全态 不抛异常`() {
        val state = ReaderBoundaryResolver.resolve(
            chapterPresent = false, bodyText = null, imageCount = 2,
        )
        assertFalse(state.ready)
        assertTrue(state.isEmptyChapter)
        assertEquals(2, state.imageCount)
        assertFalse(state.longLineOverflow)
    }

    @Test
    fun `正文空白归空章出口 空串纯空白与 null 均兜底`() {
        listOf("", "   ", null).forEach { body ->
            val state = ReaderBoundaryResolver.resolve(
                chapterPresent = true, bodyText = body, imageCount = 0,
            )
            assertTrue("空白输入应归空章：$body", state.isEmptyChapter)
            assertFalse(state.ready)
        }
    }

    @Test
    fun `正常正文就绪 不落入空态`() {
        val state = ReaderBoundaryResolver.resolve(
            chapterPresent = true, bodyText = "　　正文段落", imageCount = 0,
        )
        assertTrue(state.ready)
        assertFalse(state.isEmptyChapter)
        assertFalse(state.longLineOverflow)
        assertFalse(state.hasImages)
    }

    @Test
    fun `超长行超过阈值标记溢出 最长行字符数回传`() {
        val longLine = "字".repeat(150)
        val state = ReaderBoundaryResolver.resolve(
            chapterPresent = true, bodyText = longLine, imageCount = 0,
        )
        assertTrue(state.longLineOverflow)
        assertEquals(150, state.longestLineChars)
    }

    @Test
    fun `图片计数原样保留 与超长行可同时成立`() {
        val state = ReaderBoundaryResolver.resolve(
            chapterPresent = true,
            bodyText = "短段\n" + "字".repeat(140),
            imageCount = 3,
        )
        assertTrue(state.hasImages)
        assertEquals(3, state.imageCount)
        assertTrue(state.longLineOverflow)
        assertTrue(state.ready)
    }

    @Test
    fun `图片数负值夹到零 阈值非法回落兜底`() {
        val state = ReaderBoundaryResolver.resolve(
            chapterPresent = true, bodyText = "正文", imageCount = -5, longLineLimit = 0,
        )
        assertEquals(0, state.imageCount)
        assertEquals(ReaderBoundaryState.DEFAULT_LONG_LINE_CHARS, state.longLineChars)
        assertFalse(state.longLineOverflow)
    }
}
