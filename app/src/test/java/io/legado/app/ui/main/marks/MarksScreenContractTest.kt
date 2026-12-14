package io.legado.app.ui.main.marks

import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.Bookmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书摘统一管理屏契约断言（源码级回源）。
 *
 * 〔口径〕档位解析纯函数直调：加载 / 失败可重试 / 空数据 / 筛选无命中 / 就绪；
 * 宿主装配与跳转 / 删除 / 批量删除回调逐条回源生产源码；画面色值走 ComponentTokens，
 * 禁裸 hex 与 material3。文案字面量逐字抄自生产屏，不在测试内另造口径。
 */
class MarksScreenContractTest {

    private fun bookmarkEntry(): MarkEntry = MarkEntry.BookmarkEntry(
        Bookmark(
            bookName = "兰亭集序",
            bookAuthor = "王羲之",
            chapterName = "永和九年",
            bookText = "仰观宇宙之大",
        ),
    )

    private fun highlightEntry(): MarkEntry = MarkEntry.HighlightEntry(
        BookHighlight(
            bookName = "兰亭集序",
            bookAuthor = "王羲之",
            chapterName = "永和九年",
            bookText = "俯察品类之盛",
            note = "想法",
        ),
    )

    @Test
    fun stagePrioritizesLoadingThenFailedThenEmpty() {
        val entries = listOf(bookmarkEntry(), highlightEntry())
        assertEquals(
            MarkStage.LOADING,
            resolveMarkStage(entries, loading = true, loadFailed = false, hasFilterHit = true),
        )
        assertEquals(
            MarkStage.FAILED,
            resolveMarkStage(entries, loading = false, loadFailed = true, hasFilterHit = true),
        )
        assertEquals(
            MarkStage.EMPTY,
            resolveMarkStage(emptyList(), loading = false, loadFailed = false, hasFilterHit = false),
        )
        assertEquals(
            MarkStage.FILTERED_EMPTY,
            resolveMarkStage(entries, loading = false, loadFailed = false, hasFilterHit = false),
        )
        assertEquals(
            MarkStage.READY,
            resolveMarkStage(entries, loading = false, loadFailed = false, hasFilterHit = true),
        )
    }

    @Test
    fun activityWiresScreenAndRetainsBusinessPassthrough() {
        val src = projectFile("src/main/java/io/legado/app/ui/main/marks/MarksActivity.kt").readText()
        assertTrue("宿主必须装配 MarksScreen", src.contains("MarksScreen("))
        assertTrue("加载闸随首档收尾传入", src.contains("loading = loading"))
        assertTrue("保留跳回回调 onOpen", src.contains("onOpen = ::openMark"))
        assertTrue("保留单条删除回调 onDelete", src.contains("onDelete = ::requestDelete"))
        assertTrue("保留批量删除回调 onBatchDelete", src.contains("onBatchDelete = ::requestBatchDelete"))
        assertTrue("失败重试重新订阅双源", src.contains("collectBookmarks()") && src.contains("collectHighlights()"))
    }

    @Test
    fun screenUsesTokensAndNoRawHexOrMaterialTheme() {
        val src = projectFile("src/main/java/io/legado/app/ui/main/marks/MarksScreen.kt").readText()
        assertTrue("画面色值必须走 ComponentTokens", src.contains("ComponentTokens."))
        assertFalse("禁止内联裸 hex 色值", Regex("#[0-9A-Fa-f]{6,8}").containsMatchIn(src))
        assertFalse("禁止 material3 依赖", Regex("material3[.(]").containsMatchIn(src))
        // 三档文案逐字回源生产屏。
        assertTrue(src.contains("加载中…"))
        assertTrue(src.contains("读取书摘失败，请重试"))
        assertTrue(src.contains("暂无书签与划线"))
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp")).firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
}
