package io.legado.app.ui.book.toc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 目录页书签/多选/四档画面源码级契约断言（只读生产源文本逐字比对，不实例化 Fragment/Adapter）。 */
class TocSelectionBookmarkContractTest {

    private fun source(name: String): String = sequenceOf(
        File("src/main/java"), File("app/src/main/java"),
    ).first { it.isDirectory }.resolve("io/legado/app/ui/book/toc/$name").readText()

    private fun layout(name: String): String = sequenceOf(
        File("src/main/res/layout"), File("app/src/main/res/layout"),
    ).first { it.isDirectory }.resolve(name).readText()

    @Test
    fun `bookmark reuses dao, batch delegates to business methods, selection and phase anchors exist`() {
        val fragment = source("ChapterListFragment.kt")
        val adapter = source("ChapterListAdapter.kt")
        val tocLayout = layout("fragment_chapter_list.xml")
        val itemLayout = layout("item_chapter_list.xml")
        assertTrue(fragment.contains("appDb.bookmarkDao.flowByBook(book.name, book.author)"))
        assertTrue(fragment.contains("appDb.bookmarkDao.insert(bookmark)"))
        assertTrue(fragment.contains("appDb.bookmarkDao.delete(*existing.toTypedArray())"))
        assertFalse(fragment.contains("@Entity"))
        assertTrue(fragment.contains("CacheBook.getOrCreate(book.bookUrl)"))
        assertTrue(fragment.contains("model?.addDownload(it.index, it.index, refreshResources = refreshResources)"))
        assertTrue(fragment.contains("AudioCacheManager.cacheChapter("))
        assertFalse(fragment.contains("HttpURLConnection"))
        assertFalse(fragment.contains("OkHttpClient"))
        assertTrue(fragment.contains("override fun onLongClickChapter(chapter: BookChapter)"))
        assertTrue(adapter.contains("fun setSelectionMode(mode: Boolean)"))
        assertTrue(adapter.contains("fun setSelectedIndexes(indexes: Set<Int>)"))
        assertTrue(adapter.contains("fun setBookmarkedIndexes(indexes: Set<Int>)"))
        assertTrue(adapter.contains("callback.onToggleBookmark(chapter)"))
        assertTrue(itemLayout.contains("@+id/iv_bookmark"))
        assertTrue(tocLayout.contains("@+id/ll_toc_loading"))
        assertTrue(tocLayout.contains("@+id/ll_toc_empty"))
        assertTrue(tocLayout.contains("@+id/ll_toc_error"))
        assertTrue(tocLayout.contains("@+id/ll_selection_bar"))
        assertTrue(fragment.contains("private enum class TocPhase { Loading, Ready, Empty, Error }"))
        listOf("Loading", "Ready", "Empty", "Error").forEach {
            assertTrue(fragment.contains("tocPhase == TocPhase.$it"))
        }
    }
}
