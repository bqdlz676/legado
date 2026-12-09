package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ManualHighlightActivityTest {

    // 已退役：原断言锁旧 Activity onCreate 从 savedInstanceState 还原 editingHighlight、
    // outState 写 parcelable、findFragmentByTag(HighlightStyleDialog) 的 Fragment/Parcelable
    // 进程恢复路径；旧 ReadBookActivity 随 08fd6668b 删除，新竖排壳为 Compose 单页，尚无
    // 对应状态恢复方案（缺口 D-编辑高亮进程状态恢复，需 rememberSaveable / SavedStateHandle）。

    @Test
    fun `book metadata edits keep highlight labels synchronized`() {
        val content = readProjectFile(
            "src/main/java/io/legado/app/ui/book/info/edit/BookInfoEditViewModel.kt"
        )

        assertTrue(content.contains("appDb.runInTransaction"))
        assertTrue(content.contains("appDb.bookHighlightDao.updateBookMetadata("))
        assertTrue(content.contains("ReadBook.loadHighlights(book)"))
    }

    @Test
    fun `legacy chapter rebinding only updates the owner url`() {
        val content = readProjectFile(
            "src/main/java/io/legado/app/model/ReadBook.kt"
        )

        assertTrue(content.contains("val legacyTimes = legacyBound.map { it.time }"))
        assertTrue(content.contains("bookHighlightDao.bindChapterUrl(legacyTimes, bookChapter.url)"))
        assertTrue(
            content.contains(
                ".sortedWith(compareBy(BookHighlight::chapterPos, BookHighlight::time))"
            )
        )
    }

    private fun readProjectFile(pathInApp: String): String {
        return sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .first(File::isFile)
            .readText()
    }
}
