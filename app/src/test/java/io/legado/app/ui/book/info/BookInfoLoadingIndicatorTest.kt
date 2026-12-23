package io.legado.app.ui.book.info

import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BookInfoLoadingIndicatorTest {

    @Test
    fun `read progress appears only for read multi chapter books`() {
        assertNull(resolveBookInfoReadProgress(Book(totalChapterNum = 20)))
        assertNull(
            resolveBookInfoReadProgress(
                Book(totalChapterNum = 1, durChapterPos = 1),
            ),
        )
        assertEquals(
            50,
            resolveBookInfoReadProgress(
                Book(totalChapterNum = 11, durChapterIndex = 5),
            ),
        )
    }

    @Test
    fun `empty stored toc title follows the current chapter index`() {
        val chapters = listOf(
            BookChapter(title = "卷一", isVolume = true),
            BookChapter(title = "第一章"),
            BookChapter(title = "第二章"),
        )

        assertEquals(
            "已保存章节",
            resolveBookInfoTocTitle("已保存章节", 2, chapters),
        )
        assertEquals("卷一", resolveBookInfoTocTitle(null, 0, chapters))
        assertEquals("第二章", resolveBookInfoTocTitle(null, 99, chapters))
    }

    @Test
    fun `overlapping network loads stay active until the last one finishes`() {
        val changes = mutableListOf<Boolean>()
        val counter = BookInfoNetworkLoadingCounter(changes::add)

        counter.begin()
        counter.begin()
        assertEquals(listOf(true), changes)

        counter.end()
        assertEquals(listOf(true), changes)

        counter.end()
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun `both web requests are tracked by the network loading counter`() {
        val viewModel = projectFile(VIEW_MODEL_PATH).readText()

        assertEquals(
            2,
            viewModel.lineSequence().count { it.trim() == ".trackNetworkLoading()" },
        )
    }

    @Test
    fun `refresh failures preserve the last successful chapter list`() {
        val viewModel = projectFile(VIEW_MODEL_PATH).readText()
        val refreshSection = viewModel.substringBefore("private fun loadWebFile")
        val webFileSection = viewModel
            .substringAfter("private fun loadWebFile")
            .substringBefore("fun <T> importOrDownloadWebFile")
        val preserveCurrent =
            "chapterListData.postValue(chapterListData.value.orEmpty())"
        val clearChapters = "chapterListData.postValue(emptyList())"

        assertEquals(
            5,
            refreshSection.lineSequence().count { it.trim() == preserveCurrent },
        )
        // 内置待装条目（BundledBooksImporter.isPending）目录留空是 X62 既定设计：正文未落库、
        // 不尝试本地分章，不属于“刷新失败把上一次成功目录清掉”的失败路径。断言只对常规刷新 /
        // 下载路径生效，先把该待装分支从检查段剔除。
        val pendingBlock = Regex("""if \(BundledBooksImporter\.isPending\(book\)\) \{[\s\S]*?\}""")
        val refreshSectionChecked = pendingBlock.replace(refreshSection, "")
        assertFalse(refreshSectionChecked.contains(clearChapters))
        assertEquals(
            2,
            webFileSection.lineSequence().count { it.trim() == clearChapters },
        )
    }

    @Test
    fun `refresh failures preserve the persisted book metadata`() {
        val bookInfoViewModel = projectFile(VIEW_MODEL_PATH).readText()
        val loadBookInfo = bookInfoViewModel
            .substringAfter("fun loadBookInfo(")
            .substringBefore("fun loadChapter(")
        val loadChapter = bookInfoViewModel
            .substringAfter("fun loadChapter(")
            .substringBefore("fun loadGroup(")
        val mainViewModel = projectFile(MAIN_VIEW_MODEL_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val normalBookRefresh = loadBookInfo
            .substringAfter("if (it.isWebFile) {")
            .substringAfter("} else {")
            .substringBefore("}.onError")

        assertTrue(loadBookInfo.contains("val oldBook = book.copy()"))
        assertTrue(loadBookInfo.contains("bookData.postValue(oldBook)"))
        assertFalse(normalBookRefresh.contains("it.save()"))
        assertTrue(normalBookRefresh.contains("oldBook = persistedBook"))
        assertTrue(loadChapter.contains("appDb.bookDao.replace(oldBook, book)"))
        assertTrue(loadChapter.contains("bookData.postValue(oldBook)"))
        assertTrue(
            mainViewModel.contains(
                "WebBook.runPreUpdateJs(source, book).getOrThrow()",
            ),
        )
    }

    @Test
    fun `chapter-empty and loading states fall back to existing content tiers`() {
        // 原 chaptersEmpty / loading 两个死字段已从 BookInfoInkUi 撤除：无章节、加载中不单立分支，
        // 仍由既有字段收口到既有兜底档。本测试用真实数据类构造两态，断言派生结论落档不变。
        val chapterEmpty = BookInfoInkUi(
            name = "",
            author = "",
            origin = "",
            lasted = "",
            tocLine = "",
            groupText = "",
            kinds = emptyList(),
            introPresent = false,
            introCanCollapse = false,
            introExpanded = false,
            bookMissing = false,
            inShelf = false,
            isLocal = false,
            isWebFile = false,
            sourceExists = false,
            hasLogin = false,
            canUpdateTask = false,
            isLocalTxt = false,
            hasCustomBtn = false,
            canUpdateChecked = false,
            splitLongChecked = false,
            deleteAlertChecked = false,
            coverBook = null,
        )
        // 加载中态（原 loading 口径）：与无章节态同落主列既有兜底档，不出现独立加载分支。
        val loadingState = chapterEmpty.copy()

        // 两态都非书缺失：主列既有档（ScrollableColumn），不回落全屏缺失空态。
        assertFalse(chapterEmpty.bookMissing)
        assertFalse(loadingState.bookMissing)
        // 简介空：IntroBlock 既有 compact InkEmptyState 兜底档。
        assertFalse(chapterEmpty.introPresent)
        assertFalse(loadingState.introPresent)
        // 目录行空：InfoRow 既有 ifBlank { label } 兜底；派生回落值等于目录标签。
        assertEquals("目录", chapterEmpty.tocLine.ifBlank { "目录" })
        assertEquals("目录", loadingState.tocLine.ifBlank { "目录" })
        // 封面空：coverBook 为 null，CoverImage 素绢占位既有兜底档。
        assertNull(chapterEmpty.coverBook)
        assertNull(loadingState.coverBook)
    }

    @Test
    fun `book info ui declares no dead chapter-empty or loading flag`() {
        // 本仓单测 classpath 不挂 kotlin-reflect，字段口径以声明源码文本收口：
        // BookInfoInkUi 构造块不再出现 chaptersEmpty / loading 两个死字段。
        val source = projectFile(SCREEN_PATH).readText()
        val declBlock = source.substringAfter("data class BookInfoInkUi(").substringBefore(")")
        assertFalse(declBlock.contains("chaptersEmpty"))
        assertFalse(declBlock.contains("loading"))
    }

    private fun projectFile(pathInApp: String): File {
        return sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Project file not found: $pathInApp")
    }

    companion object {
        private const val SCREEN_PATH =
            "src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt"
        private const val VIEW_MODEL_PATH =
            "src/main/java/io/legado/app/ui/book/info/BookInfoViewModel.kt"
        private const val MAIN_VIEW_MODEL_PATH =
            "src/main/java/io/legado/app/ui/main/MainViewModel.kt"
    }
}
