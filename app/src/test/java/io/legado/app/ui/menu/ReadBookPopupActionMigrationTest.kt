package io.legado.app.ui.menu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadBookPopupActionMigrationTest {

    @Test
    fun `reader source actions use the shared vertical popup menu`() {
        val source = readProjectFile(READ_MENU)

        assertFalse(source.contains("import androidx.appcompat.widget.PopupMenu"))
        assertOrdered(
            source,
            "val hasLogin = ReadBook.bookSource?.hasLogin() == true",
            "val canPay = hasLogin",
            "&& ReadBook.curTextChapter?.isVip == true",
            "&& ReadBook.curTextChapter?.isPay != true",
            "item(context.getString(R.string.login), \"login\", hasLogin)",
            "item(context.getString(R.string.chapter_pay), \"chapterPay\", canPay)",
            "item(context.getString(R.string.edit_book_source), \"editSource\")",
            "item(context.getString(R.string.disable_book_source), \"disableSource\")",
            "\"login\" -> callBack.showLogin()",
            "\"chapterPay\" -> callBack.payAction()",
            "\"editSource\" -> callBack.openSourceEditActivity()",
            "\"disableSource\" -> callBack.disableSource()"
        )
        assertFalse(
            "legacy reader source menu should be removed",
            sequenceOf(File(SOURCE_MENU), File("app/$SOURCE_MENU")).any(File::isFile)
        )
    }

    @Test
    fun `reader long press menus use the shared vertical popup action menu`() {
        val activity = readProjectFile(READ_BOOK_ACTIVITY)
        val menu = readProjectFile(READ_MENU_CONTROLLER)
        val changeMenu = section(
            menu,
            "internal fun showChangeSourceMenu(anchor: View)",
            "internal fun showRefreshMenu(anchor: View)"
        )
        val refreshMenu = section(
            menu,
            "internal fun showRefreshMenu(anchor: View)",
            "internal fun showBookChangeSource()"
        )

        assertFalse(activity.contains("import androidx.appcompat.widget.PopupMenu"))
        assertFalse(activity.contains("PopupMenu.OnMenuItemClickListener"))
        assertFalse(activity.contains("PopupMenu(this, it)"))
        assertFalse(activity.contains("applyOpenTint"))
        assertFalse(activity.contains("inflate(R.menu.book_read_change_source)"))
        assertFalse(activity.contains("inflate(R.menu.book_read_refresh)"))
        listOf(CHANGE_SOURCE_MENU, REFRESH_MENU).forEach { path ->
            assertFalse(
                "$path should be removed",
                sequenceOf(File(path), File("app/$path")).any(File::isFile)
            )
        }
        assertContains(activity, "showChangeSourceMenu(it)")
        assertContains(activity, "showRefreshMenu(it)")
        assertOrdered(
            changeMenu,
            "item(activity.getString(R.string.chapter_change_source), \"chapter\")",
            "item(activity.getString(R.string.batch_chapter_change_source), \"batchChapter\")",
            "item(activity.getString(R.string.book_change_source), \"book\")",
            "\"chapter\" -> showChapterChangeSource()",
            "\"batchChapter\" -> showChapterChangeSource(batchMode = true)",
            "\"book\" -> showBookChangeSource()"
        )
        assertOrdered(
            refreshMenu,
            "item(activity.getString(R.string.menu_refresh_dur), \"dur\")",
            "item(activity.getString(R.string.menu_refresh_after), \"after\")",
            "item(activity.getString(R.string.menu_refresh_all), \"all\")",
            "\"dur\" -> refreshDurChapter()",
            "\"after\" -> refreshAfterChapters()",
            "\"all\" -> refreshAllChapters()"
        )
    }

    @Test
    fun `reader source actions preserve dialog inputs and menu dismissal`() {
        val menu = readProjectFile(READ_MENU_CONTROLLER)
        val book = section(
            menu,
            "internal fun showBookChangeSource()",
            "private fun showChapterChangeSource(batchMode: Boolean = false)"
        )
        val chapter = section(
            menu,
            "private fun showChapterChangeSource(batchMode: Boolean = false)",
            "internal fun refreshDurChapter()"
        )

        assertOrdered(
            book,
            "exposedReadMenu.runMenuOut()",
            "ReadBook.book?.let",
            "ChangeBookSourceDialog(it.name, it.author)"
        )
        assertOrdered(
            chapter,
            "lifecycleScope.launch",
            "val book = ReadBook.book ?: return@launch",
            "appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)",
            "exposedReadMenu.runMenuOut()",
            "ChangeChapterSourceDialog(",
            "batchMode = batchMode"
        )
    }

    @Test
    fun `reader refresh actions preserve review reset and cache behavior`() {
        val activity = readProjectFile(READ_BOOK_ACTIVITY)
        val menu = readProjectFile(READ_MENU_CONTROLLER)
        val current = section(
            menu,
            "internal fun refreshDurChapter()",
            "private fun refreshAfterChapters()"
        )
        val after = section(
            menu,
            "private fun refreshAfterChapters()",
            "private fun refreshAllChapters()"
        )
        val all = section(
            menu + activity,
            "private fun refreshAllChapters()",
            "override fun onCompatOptionsItemSelected"
        )
        val refreshContentEvent = section(
            activity,
            "observeEvent<Boolean>(EventBus.REFRESH_BOOK_CONTENT)",
            "observeEvent<Boolean>(EventBus.REFRESH_BOOK_TOC)"
        )

        assertOrdered(
            current,
            "resetReviewSummaryState()",
            "if (ReadBook.bookSource == null)",
            "upContent()",
            "ReadBook.curTextChapter = null",
            "readView.upContent()",
            "readViewModel.refreshContentDur(it)"
        )
        assertOrdered(
            after,
            "resetReviewSummaryState()",
            "if (ReadBook.bookSource == null)",
            "upContent()",
            "ReadBook.clearTextChapter()",
            "readView.upContent()",
            "readViewModel.refreshContentAfter(it)"
        )
        assertOrdered(
            all,
            "if (ReadBook.bookSource == null)",
            "resetReviewSummaryState()",
            "upContent()",
            "refreshContentAll(it)"
        )
        assertContains(refreshContentEvent, "refreshDurChapter()")
        assertFalse(refreshContentEvent.contains("viewModel.refreshContentDur"))
    }

    @Test
    fun `toolbar clicks route through the same reader actions`() {
        // 菜单命令分派已搬入 MenuActionController；拼读 Activity + 分派控制器两件，断言不弱化。
        val source = readProjectFile(READ_BOOK_ACTIVITY) + readProjectFile(MENU_ACTION_CONTROLLER)

        assertContains(source, "menu.iconItemOnLongClick(R.id.menu_change_source)")
        assertContains(source, "menu.iconItemOnLongClick(R.id.menu_refresh)")
        assertContains(source, "R.id.menu_change_source -> activity.readerMenuController.showBookChangeSource()")
        assertContains(source, "R.id.menu_refresh -> activity.readerMenuController.refreshDurChapter()")
        listOf(
            "R.id.menu_book_change_source",
            "R.id.menu_chapter_change_source",
            "R.id.menu_refresh_dur",
            "R.id.menu_refresh_after",
            "R.id.menu_refresh_all"
        ).forEach { assertFalse(source.contains(it)) }
    }

    private fun section(source: String, start: String, end: String): String {
        val startIndex = source.indexOf(start)
        val endIndex = source.indexOf(end, startIndex + start.length)
        assertTrue("ReadBookActivity.kt should contain $start before $end", startIndex >= 0 && endIndex > startIndex)
        return source.substring(startIndex, endIndex)
    }

    private fun assertOrdered(source: String, vararg snippets: String) {
        var previous = -1
        snippets.forEach { snippet ->
            val current = source.indexOf(snippet, previous + 1)
            assertTrue("ReadBookActivity.kt should contain $snippet after the previous action", current > previous)
            previous = current
        }
    }

    private fun assertContains(source: String, expected: String) {
        assertTrue("ReadBookActivity.kt should contain $expected", source.contains(expected))
    }

    private fun readProjectFile(pathInApp: String): String =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?.readText()
            ?.replace("\r\n", "\n")
            .orEmpty()

    private companion object {
        const val READ_BOOK_ACTIVITY = "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt"
        const val MENU_ACTION_CONTROLLER = "src/main/java/io/legado/app/ui/book/read/MenuActionController.kt"
        const val READ_MENU_CONTROLLER = "src/main/java/io/legado/app/ui/book/read/ReaderMenuController.kt"
        const val READ_MENU = "src/main/java/io/legado/app/ui/book/read/ReadMenu.kt"
        const val CHANGE_SOURCE_MENU = "src/main/res/menu/book_read_change_source.xml"
        const val REFRESH_MENU = "src/main/res/menu/book_read_refresh.xml"
        const val SOURCE_MENU = "src/main/res/menu/book_read_source.xml"
    }
}
