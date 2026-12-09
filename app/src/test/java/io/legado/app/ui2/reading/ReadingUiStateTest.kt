package io.legado.app.ui2.reading

import io.legado.app.ui2.reading.state.EmptyReason
import io.legado.app.ui2.reading.state.ReadingEvent
import io.legado.app.ui2.reading.state.ReadingEvent.NextPage
import io.legado.app.ui2.reading.state.ReadingEvent.OpenCatalog
import io.legado.app.ui2.reading.state.ReadingEvent.PickSkin
import io.legado.app.ui2.reading.state.ReadingEvent.PrevPage
import io.legado.app.ui2.reading.state.ReadingEvent.TapCenter
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.state.ReadingUiState.Empty
import io.legado.app.ui2.reading.state.ReadingUiState.Error
import io.legado.app.ui2.skin.model.SkinId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 四态可构造、重试标记、空段落列表可显示、空态必带引导文案，以及事件载荷留存。 */
class ReadingUiStateTest {

    @Test
    fun `loading state retains progress`() {
        val state = ReadingUiState.Loading(0.42f)
        assertTrue(state is ReadingUiState.Loading)
        assertEquals(0.42f, (state as ReadingUiState.Loading).progress, 0f)
    }

    @Test
    fun `content state retains book chapter paragraphs progress`() {
        val state = ReadingUiState.Content(
            bookTitle = "红楼梦",
            chapterTitle = "第一回",
            paragraphs = listOf("段落一", "段落二"),
            progress = 0.32f,
        )
        assertTrue(state is ReadingUiState.Content)
        val content = state as ReadingUiState.Content
        assertEquals("红楼梦", content.bookTitle)
        assertEquals("第一回", content.chapterTitle)
        assertEquals(listOf("段落一", "段落二"), content.paragraphs)
        assertEquals(0.32f, content.progress, 0f)
    }

    @Test
    fun `content state accepts empty paragraph list`() {
        val state = ReadingUiState.Content(
            bookTitle = "书",
            chapterTitle = "章",
            paragraphs = emptyList(),
            progress = 0f,
        )
        assertTrue((state as ReadingUiState.Content).paragraphs.isEmpty())
    }

    @Test
    fun `empty state retains reason hint action label`() {
        val state = Empty(
            reason = EmptyReason.NoContent,
            hint = "这一章暂时没有正文。",
            actionLabel = "换一章看看",
        )
        assertEquals(EmptyReason.NoContent, state.reason)
        assertEquals("这一章暂时没有正文。", state.hint)
        assertEquals("换一章看看", state.actionLabel)
    }

    @Test
    fun `empty state hint is never blank`() {
        val state = Empty(EmptyReason.NoBook, "回书架挑一本书。", null)
        assertTrue(state.hint.isNotBlank())
    }

    @Test
    fun `empty state action label may be null`() {
        val state = Empty(EmptyReason.FilteredOut, "放宽筛选后再试。", null)
        assertNull(state.actionLabel)
    }

    @Test
    fun `error state retains reason and retryable flag`() {
        val state = Error(reason = "网络断开", retryable = true)
        assertEquals("网络断开", state.reason)
        assertTrue(state.retryable)
    }

    @Test
    fun `error state non retryable flag retained`() {
        val state = Error(reason = "书籍已损坏", retryable = false)
        assertFalse(state.retryable)
    }

    @Test
    fun `empty reason enum has three variants`() {
        assertEquals(3, EmptyReason.entries.size)
    }

    @Test
    fun `tap center next prev are singleton events`() {
        assertTrue(TapCenter is ReadingEvent)
        assertTrue(NextPage is ReadingEvent)
        assertTrue(PrevPage is ReadingEvent)
    }

    @Test
    fun `open catalog retains chapter index`() {
        val event = OpenCatalog(chapterIndex = 7)
        assertEquals(7, event.chapterIndex)
    }

    @Test
    fun `pick skin retains skin id`() {
        val event = PickSkin(skinId = SkinId("silk-ink-gold"))
        assertEquals("silk-ink-gold", event.skinId.value)
    }
}
