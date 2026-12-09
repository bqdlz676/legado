package io.legado.app.ui2.shelfpage

import io.legado.app.ui2.shelfpage.state.ShelfBook
import io.legado.app.ui2.shelfpage.state.ShelfEmptyReason
import io.legado.app.ui2.shelfpage.state.ShelfUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四态可构造性、空态文案兜底、错误态离线 / 重试标记、Content 选中态单测。
 */
class ShelfUiStateTest {

    private fun sampleBook() = ShelfBook.of(
        id = "b1",
        title = "诗经",
        author = "佚名",
        coverSeed = 7L,
        progress = 0.5f,
        unread = 2,
        spineWidthDp = 28f,
    )

    @Test
    fun `loading state carries progress and step`() {
        val state = ShelfUiState.Loading(progress = 0.3f, step = "整理书架")
        assertEquals(0.3f, state.progress, 1e-6f)
        assertEquals("整理书架", state.step)
    }

    @Test
    fun `content state carries books and selected id`() {
        val state = ShelfUiState.Content(listOf(sampleBook()), selectedId = "b1")
        assertEquals(1, state.books.size)
        assertEquals("b1", state.selectedId)
    }

    @Test
    fun `empty state carries reason hint and action label`() {
        val state = ShelfUiState.Empty(
            reason = ShelfEmptyReason.NoBooks,
            hint = "架上还空着",
            actionLabel = "去导入",
        )
        assertEquals(ShelfEmptyReason.NoBooks, state.reason)
        assertEquals("架上还空着", state.hint)
        assertEquals("去导入", state.actionLabel)
    }

    @Test
    fun `error state carries reason retryable and offline flags`() {
        val state = ShelfUiState.Error(reason = "加载失败", retryable = false, offline = false)
        assertEquals("加载失败", state.reason)
        assertFalse(state.retryable)
        assertFalse(state.offline)
    }

    @Test
    fun `empty state is well formed with hint alone`() {
        val state = ShelfUiState.Empty(ShelfEmptyReason.NothingMatched, "没有匹配的书", null)
        assertTrue(state.isWellFormed)
    }

    @Test
    fun `empty state is well formed with action label alone`() {
        val state = ShelfUiState.Empty(ShelfEmptyReason.ImportNever, "", "去导入")
        assertTrue(state.isWellFormed)
    }

    @Test
    fun `empty state is malformed when both hint and label are blank`() {
        val state = ShelfUiState.Empty(ShelfEmptyReason.NoBooks, "   ", null)
        assertFalse(state.isWellFormed)
    }

    @Test
    fun `empty state has action when label present`() {
        val state = ShelfUiState.Empty(ShelfEmptyReason.NoBooks, "提示", "去导入")
        assertTrue(state.hasAction)
    }

    @Test
    fun `empty state has no action when label null`() {
        val state = ShelfUiState.Empty(ShelfEmptyReason.NoBooks, "提示", null)
        assertFalse(state.hasAction)
    }

    @Test
    fun `error offline flag can be true independently of retryable`() {
        val offline = ShelfUiState.Error(reason = "断网", retryable = true, offline = true)
        assertTrue(offline.offline)
        assertTrue(offline.retryable)
    }

    @Test
    fun `content selected id defaults to null`() {
        val state = ShelfUiState.Content(emptyList(), selectedId = null)
        assertNull(state.selectedId)
    }

    @Test
    fun `empty reason enum covers three causes`() {
        assertEquals(
            listOf(ShelfEmptyReason.NoBooks, ShelfEmptyReason.NothingMatched, ShelfEmptyReason.ImportNever),
            ShelfEmptyReason.entries.toList(),
        )
    }

    @Test
    fun `non retryable error still exposes reason text`() {
        val state = ShelfUiState.Error(reason = "书源已失效", retryable = false, offline = false)
        assertEquals("书源已失效", state.reason)
        assertFalse(state.retryable)
    }
}
