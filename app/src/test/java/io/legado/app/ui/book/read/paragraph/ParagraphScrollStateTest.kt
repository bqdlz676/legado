package io.legado.app.ui.book.read.paragraph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 落文 · 段落滚动状态机单测（纯 JVM）：朗读跟随请求与程序化定位的现行性判定，
 * 用户翻页 / 换章 / 旧布局回调使待办失效，手动滚动与程序化完成的边界口径在此断言。
 */
class ParagraphScrollStateTest {
    @Test
    fun imageLayoutDoesNotCancelPendingSpeechFollow() {
        val state = ParagraphScrollState()
        val request = state.requestSpeechFollow()
        state.onScrolled()
        assertEquals(true, state.isSpeechRequestCurrent(request))
    }

    @Test
    fun userNavigationCancelsQueuedFollowAndOldPositioningCompletion() {
        val state = ParagraphScrollState()
        val positioning = state.beginProgrammaticScroll()
        val follow = state.requestSpeechFollow()
        state.beginUserScroll()
        assertFalse(state.isSpeechRequestCurrent(follow))
        assertFalse(state.completeProgrammaticScroll(positioning))
        assertFalse(state.isProgrammatic)
    }

    @Test
    fun oldLayoutCallbackCannotFinishNewViewportRestoration() {
        val state = ParagraphScrollState()
        val old = state.beginProgrammaticScroll()
        val restored = state.beginProgrammaticScroll()
        assertFalse(state.completeProgrammaticScroll(old))
        assertEquals(true, state.isProgrammatic)
        assertEquals(true, state.completeProgrammaticScroll(restored))
        assertFalse(state.isProgrammatic)
    }

    @Test
    fun imageRelayoutAfterUserScrollStopsDoesNotCancelNewFollow() {
        val state = ParagraphScrollState()
        state.beginUserScroll()
        state.onScrolled()
        state.onIdle()
        val request = state.requestSpeechFollow()
        state.onScrolled()
        assertEquals(true, state.isSpeechRequestCurrent(request))
    }

    @Test
    fun changedChapterInvalidatesPendingWork() {
        val state = ParagraphScrollState()
        val positioning = state.beginProgrammaticScroll()
        val speech = state.requestSpeechFollow()
        state.invalidate()
        assertFalse(state.completeProgrammaticScroll(positioning))
        assertFalse(state.isSpeechRequestCurrent(speech))
    }
}
