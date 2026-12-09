package io.legado.app.ui2.shelfpage

import io.legado.app.ui2.shelfpage.state.ShelfBook
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ShelfBook 边界归一单测：进度 0/1 边界、越界与非有限值收敛、未读负数收敛、书脊宽度下限。
 */
class ShelfBookTest {

    private fun book(progress: Float, unread: Int, spineWidthDp: Float) = ShelfBook.of(
        id = "b1",
        title = "诗经",
        author = "佚名",
        coverSeed = 7L,
        progress = progress,
        unread = unread,
        spineWidthDp = spineWidthDp,
    )

    @Test
    fun `progress zero boundary is kept`() {
        assertEquals(0f, book(0f, 0, 28f).progress, 1e-6f)
    }

    @Test
    fun `progress one boundary is kept`() {
        assertEquals(1f, book(1f, 0, 28f).progress, 1e-6f)
    }

    @Test
    fun `progress above one clamps to one`() {
        assertEquals(1f, book(1.6f, 0, 28f).progress, 1e-6f)
    }

    @Test
    fun `progress below zero clamps to zero`() {
        assertEquals(0f, book(-0.4f, 0, 28f).progress, 1e-6f)
    }

    @Test
    fun `progress NaN falls back to zero`() {
        assertEquals(0f, book(Float.NaN, 0, 28f).progress, 1e-6f)
    }

    @Test
    fun `progress positive infinity falls back to zero`() {
        assertEquals(0f, book(Float.POSITIVE_INFINITY, 0, 28f).progress, 1e-6f)
    }

    @Test
    fun `negative unread converges to zero`() {
        assertEquals(0, book(0.5f, -5, 28f).unread)
    }

    @Test
    fun `zero unread stays zero`() {
        assertEquals(0, book(0.5f, 0, 28f).unread)
    }

    @Test
    fun `positive unread is kept`() {
        assertEquals(3, book(0.5f, 3, 28f).unread)
    }

    @Test
    fun `spine width below floor rises to floor`() {
        assertEquals(ShelfBook.MIN_SPINE_WIDTH_DP, book(0.5f, 0, 8f).spineWidthDp, 1e-6f)
    }

    @Test
    fun `spine width above floor is kept`() {
        assertEquals(32f, book(0.5f, 0, 32f).spineWidthDp, 1e-6f)
    }

    @Test
    fun `identity fields round trip`() {
        val source = ShelfBook.of("b9", "楚辞", "屈原", 42L, 0.2f, 1, 30f)
        assertEquals("b9", source.id)
        assertEquals("楚辞", source.title)
        assertEquals("屈原", source.author)
        assertEquals(42L, source.coverSeed)
    }

    @Test
    fun `floor constant is twenty four dp`() {
        assertEquals(24f, ShelfBook.MIN_SPINE_WIDTH_DP, 1e-6f)
    }
}
