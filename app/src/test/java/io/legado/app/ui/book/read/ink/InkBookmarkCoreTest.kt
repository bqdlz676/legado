package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.Bookmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读壳书签直达纯裁决单测（P2 单 1 验收锚点：判重四档 / 摘录截断 / 条目装配四字段）。
 *
 * 可达性（菜单行渲染）与落库 / 反馈（DAO 写入、Toast）属宿主 Activity 链路，
 * 需 Robolectric / 真机环境，不在本纯 JVM 件覆盖；本件只锁可在 JVM 层验死的裁决口径。
 */
class InkBookmarkCoreTest {

    @Test
    fun `判重同章同偏移命中同一处`() {
        assertTrue(InkBookmarkCore.isSameSpot(3, 42, 3, 42))
    }

    @Test
    fun `判重邻字偏移相差一字内仍视为同一处`() {
        assertTrue(InkBookmarkCore.isSameSpot(3, 42, 3, 43))
        assertTrue(InkBookmarkCore.isSameSpot(3, 42, 3, 41))
    }

    @Test
    fun `判重跨章不命中`() {
        assertFalse(InkBookmarkCore.isSameSpot(3, 42, 4, 42))
    }

    @Test
    fun `判重同章偏移相差两字以上不命中`() {
        assertFalse(InkBookmarkCore.isSameSpot(3, 42, 3, 45))
        assertFalse(InkBookmarkCore.isSameSpot(3, 0, 3, 2))
    }

    @Test
    fun `摘录剥除空白超限折省略号`() {
        assertEquals("", InkBookmarkCore.excerpt(null))
        assertEquals("", InkBookmarkCore.excerpt("   \n\t "))
        assertEquals("床前明月光", InkBookmarkCore.excerpt("床 前 明 月 光"))
        val longText = "一".repeat(30)
        val excerpt = InkBookmarkCore.excerpt(longText)
        assertEquals(InkBookmarkCore.EXCERPT_MAX + 1, excerpt.length)
        assertTrue(excerpt.endsWith("…"))
    }

    @Test
    fun `装配书签四字段与宿主快照一致`() {
        val bookmark: Bookmark = InkBookmarkCore.assemble(
            bookName = "示例书名",
            bookAuthor = "示例作者",
            chapterIndex = 2,
            chapterPos = 108,
            chapterName = "第三回",
            excerpt = "正文摘录",
        )
        assertEquals("示例书名", bookmark.bookName)
        assertEquals("示例作者", bookmark.bookAuthor)
        assertEquals(2, bookmark.chapterIndex)
        assertEquals(108, bookmark.chapterPos)
        assertEquals("第三回", bookmark.chapterName)
        assertEquals("正文摘录", bookmark.bookText)
    }
}
