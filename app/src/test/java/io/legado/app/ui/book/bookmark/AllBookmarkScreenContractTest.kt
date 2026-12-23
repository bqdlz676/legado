package io.legado.app.ui.book.bookmark

import io.legado.app.data.entities.Bookmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 所有书签屏契约断言（源码级回源）。
 *
 * 〔口径〕档位解析纯函数直调：加载 / 失败可重试 / 空数据 / 筛选无命中 / 就绪；
 * 宿主装配与业务回调逐条回源生产源码；画面色值走 ComponentTokens，禁裸 hex 与 material3。
 * 文案字面量逐字抄自生产屏，不在测试内另造口径。
 */
class AllBookmarkScreenContractTest {

    private fun bookmark(time: Long = 1L) = Bookmark(
        time = time,
        bookName = "兰亭集序",
        bookAuthor = "王羲之",
        chapterIndex = 0,
        chapterPos = 0,
        chapterName = "永和九年",
        bookText = "仰观宇宙之大",
        content = "备注",
    )

    @Test
    fun stagePrioritizesLoadingThenFailedThenEmpty() {
        val entries = listOf(bookmark())
        // 加载闸优先于一切档位。
        assertEquals(
            BookmarkStage.LOADING,
            resolveBookmarkStage(entries, loading = true, loadFailed = false, hasFilterHit = true),
        )
        // 失败可重试优先于空态。
        assertEquals(
            BookmarkStage.FAILED,
            resolveBookmarkStage(entries, loading = false, loadFailed = true, hasFilterHit = true),
        )
        assertEquals(
            BookmarkStage.EMPTY,
            resolveBookmarkStage(emptyList(), loading = false, loadFailed = false, hasFilterHit = false),
        )
        assertEquals(
            BookmarkStage.FILTERED_EMPTY,
            resolveBookmarkStage(entries, loading = false, loadFailed = false, hasFilterHit = false),
        )
        assertEquals(
            BookmarkStage.READY,
            resolveBookmarkStage(entries, loading = false, loadFailed = false, hasFilterHit = true),
        )
    }

    @Test
    fun activityWiresScreenAndRetainsBusinessPassthrough() {
        val src = projectFile("src/main/java/io/legado/app/ui/book/bookmark/AllBookmarkActivity.kt").readText()
        assertTrue("宿主必须 setContent 装配 AllBookmarkScreen", src.contains("AllBookmarkScreen("))
        assertTrue("保留导出目录契约", src.contains("HandleFileContract"))
        assertTrue("保留跳正文回调 onItemClick", src.contains("onItemClick = ::onItemClick"))
        assertTrue("保留详情 / 长按回调 onItemLongClick", src.contains("onItemLongClick = ::onItemLongClick"))
        assertTrue("批量删除交 ViewModel 透传", src.contains("onBatchDelete = ::onBatchDelete"))
        assertTrue("失败重试重新订阅全量 Flow", src.contains("onRetry = ::collectBookmarks"))
        assertFalse("宿主不再装配旧 ViewBinding", src.contains("ActivityAllBookmarkBinding"))
    }

    @Test
    fun screenUsesTokensAndNoRawHexOrMaterialTheme() {
        val src = projectFile("src/main/java/io/legado/app/ui/book/bookmark/AllBookmarkScreen.kt").readText()
        assertTrue("画面色值必须走 ComponentTokens", src.contains("ComponentTokens."))
        assertFalse("禁止内联裸 hex 色值", Regex("#[0-9A-Fa-f]{6,8}").containsMatchIn(src))
        assertFalse("禁止 material3 依赖", Regex("material3[.(]").containsMatchIn(src))
        // 三档文案逐字回源生产屏。
        assertTrue(src.contains("加载中…"))
        assertTrue(src.contains("读取书签失败，请重试"))
        assertTrue(src.contains("暂无书签"))
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp")).firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
}
