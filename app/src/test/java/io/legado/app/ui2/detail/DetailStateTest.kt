package io.legado.app.ui2.detail

import io.legado.app.ui2.detail.state.BookDetail
import io.legado.app.ui2.detail.state.DetailStats
import io.legado.app.ui2.detail.state.DetailUiState
import io.legado.app.ui2.detail.state.ReadStatus
import io.legado.app.ui2.detail.state.readStatusLabel
import io.legado.app.ui2.detail.state.summarize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 四态 headline / canRetry 语义、进度夹取、状态文案与统计汇总的纯 JVM 校验。 */
class DetailStateTest {

    private fun detail(chapterCount: Int = 10, lastRead: Int = 3): BookDetail = BookDetail(
        name = "红楼梦",
        author = "曹雪芹",
        coverUrl = null,
        intro = "满纸荒唐言。",
        tags = listOf("古典"),
        wordCount = 730_000,
        chapterCount = chapterCount,
        lastReadChapter = lastRead,
        status = ReadStatus.Reading,
    )

    @Test
    fun `loading headline is non blank`() {
        assertTrue(DetailUiState.Loading.headline().isNotBlank())
    }

    @Test
    fun `loading cannot retry`() {
        assertFalse(DetailUiState.Loading.canRetry())
    }

    @Test
    fun `ready headline retains book name`() {
        val state = DetailUiState.Ready(detail())
        assertEquals("红楼梦", state.headline())
    }

    @Test
    fun `ready headline falls back when name blank`() {
        val state = DetailUiState.Ready(detail().copy(name = "   "))
        assertEquals("未命名书籍", state.headline())
    }

    @Test
    fun `ready cannot retry`() {
        assertFalse(DetailUiState.Ready(detail()).canRetry())
    }

    @Test
    fun `empty headline is non blank`() {
        assertTrue(DetailUiState.Empty("书不见了").headline().isNotBlank())
    }

    @Test
    fun `empty can retry`() {
        assertTrue(DetailUiState.Empty("书不见了").canRetry())
    }

    @Test
    fun `empty blank reason falls back to default copy`() {
        assertEquals("暂无可用书籍信息", DetailUiState.Empty("  ").headline())
    }

    @Test
    fun `failed headline is non blank`() {
        assertTrue(DetailUiState.Failed("网络断开").headline().isNotBlank())
    }

    @Test
    fun `failed can retry`() {
        assertTrue(DetailUiState.Failed("网络断开").canRetry())
    }

    @Test
    fun `failed blank message falls back to default copy`() {
        assertEquals("详情加载失败", DetailUiState.Failed("").headline())
    }

    @Test
    fun `progress percent zero chapters is zero`() {
        assertEquals(0f, detail(chapterCount = 0, lastRead = 5).progressPercent(), 0f)
    }

    @Test
    fun `progress percent normal ratio`() {
        assertEquals(0.3f, detail(chapterCount = 10, lastRead = 3).progressPercent(), 1e-6f)
    }

    @Test
    fun `progress percent overshoot clamps to one`() {
        assertEquals(1f, detail(chapterCount = 10, lastRead = 12).progressPercent(), 0f)
    }

    @Test
    fun `progress percent negative chapter clamps to zero`() {
        assertEquals(0f, detail(chapterCount = 10, lastRead = -2).progressPercent(), 0f)
    }

    @Test
    fun `read status labels cover three variants`() {
        assertEquals("未读", readStatusLabel(ReadStatus.Unread))
        assertEquals("在读", readStatusLabel(ReadStatus.Reading))
        assertEquals("已读完", readStatusLabel(ReadStatus.Finished))
    }

    @Test
    fun `summarize keeps opens and minutes in one line`() {
        val line = summarize(DetailStats(opens = 3, readMinutes = 126))
        assertTrue(line.contains("打开 3 次"))
        assertTrue(line.contains("126 分钟"))
        assertFalse(line.contains("\n"))
    }

    @Test
    fun `summarize coerces negative counts to zero`() {
        val line = summarize(DetailStats(opens = -4, readMinutes = -9))
        assertTrue(line.contains("打开 0 次"))
        assertTrue(line.contains("0 分钟"))
        assertFalse(line.contains("-"))
    }
}
