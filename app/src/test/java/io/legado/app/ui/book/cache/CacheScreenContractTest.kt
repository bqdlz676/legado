package io.legado.app.ui.book.cache

import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 离线缓存页 Compose 装配对账测试。
 *
 * 口径：状态机档位解析、旧控件清点覆盖、行状态文案解析为纯函数直调；
 * 画面色值契约由源码文本扫描兜底（禁裸 hex / MaterialTheme 固定色）。
 */
class CacheScreenContractTest {

    private fun labels(
        localBook: String = "本地书籍",
        downloadCount: String = "已下载 %1\$d/%2\$d",
        loading: String = "加载中…",
    ): CacheLabels = CacheLabels(
        emptyMessage = "没有书籍",
        export = "导出",
        authorShow = "作者：%s",
        localBook = localBook,
        downloadCount = downloadCount,
        loading = loading,
        confirmTitle = "提醒",
        confirmMessage = "是否确认开始缓存？",
        confirmYes = "确认",
        confirmNo = "取消",
        startLabel = "开始下载",
        stopLabel = "停止",
        group = "分组",
        overflow = "菜单",
    )

    @Test
    fun stagePrioritizesConfirmThenLoadingThenEmpty() {
        val books = listOf(Book(bookUrl = "u1", name = "书", author = "作者", totalChapterNum = 5))
        // 待确认优先于一切档位，确认框浮在当前内容之上。
        assertEquals(CacheStage.CONFIRM, resolveCacheStage(books, loading = true, confirmPending = true))
        // 尚未流出数据且在加载出 LOADING。
        assertEquals(CacheStage.LOADING, resolveCacheStage(emptyList(), loading = true, confirmPending = false))
        // 列表为空出 EMPTY。
        assertEquals(CacheStage.EMPTY, resolveCacheStage(emptyList(), loading = false, confirmPending = false))
        // 其余出 READY。
        assertEquals(CacheStage.READY, resolveCacheStage(books, loading = false, confirmPending = false))
    }

    @Test
    fun inventoryCoversLegacyLayoutAndMenuControls() {
        val legacyIds = setOf(
            "title_bar",
            "recycler_view",
            "menu_download",
            "menu_download_after",
            "menu_download_all",
            "menu_book_group",
            "menu_export_all",
            "menu_enable_replace",
            "menu_enable_custom_export",
            "menu_export_web_dav",
            "menu_export_no_chapter_name",
            "menu_export_pics_file",
            "menu_parallel_export",
            "menu_export_folder",
            "menu_export_file_name",
            "menu_export_type",
            "menu_export_charset",
            "menu_log",
            "iv_download",
            "tv_export",
        )
        val seen = CacheControls.inventory.map { it.legacyId }.toSet()
        assertTrue("清点清单漏掉旧控件：${legacyIds - seen}", legacyIds.all { it in seen })
        // 清单内每个槽位都有可读标签，不允许空槽。
        assertTrue(CacheControls.inventory.all { it.label.isNotBlank() && it.slot.isNotBlank() })
    }

    @Test
    fun screenUsesTokensAndNoRawHexOrMaterialTheme() {
        val src = projectFile(
            "src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt"
        ).readText()
        assertTrue("画面色值必须走 ComponentTokens", src.contains("ComponentTokens."))
        assertFalse("禁止内联裸 hex 色值", Regex("#[0-9A-Fa-f]{6,8}").containsMatchIn(src))
        // 只拦 MaterialTheme 成员访问 / 构造调用；KDoc 里复述禁令的词面不算使用。
        assertFalse("禁止 MaterialTheme 固定色", Regex("MaterialTheme[.(]").containsMatchIn(src))
    }

    @Test
    fun rowStatusResolverCoversLocalCachedAndLoading() {
        // 本地书夹具必须置本地类型位：isLocal 先看 type==0 的 origin 分支，否则走 type and local 位。
        val local = Book(
            bookUrl = "l1", name = "本地书", origin = "loc_book",
            type = BookType.text or BookType.local,
        )
        val online = Book(
            bookUrl = "n1",
            name = "在线书",
            origin = "http://example.com",
            totalChapterNum = 12,
        )
        val cacheChapters = mapOf(online.bookUrl to HashSet<String>().apply { repeat(7) { add("c$it") } })

        assertEquals("本地书籍", cacheBookStatus(emptyMap(), local, labels()))
        assertEquals("已下载 7/12", cacheBookStatus(cacheChapters, online, labels()))
        assertEquals("加载中…", cacheBookStatus(emptyMap(), online, labels()))
    }

    @Test
    fun activityWiresComposeScreenAndRetainsExportCallbacks() {
        val src = projectFile(
            "src/main/java/io/legado/app/ui/book/cache/CacheActivity.kt"
        ).readText()
        assertTrue("宿主必须 setContent 装配 CacheScreen", src.contains("CacheScreen("))
        assertTrue("宿主保留导出目录契约", src.contains("HandleFileContract"))
        assertTrue("宿主保留章节自定义导出对话框", src.contains("configExportSection"))
        assertTrue("宿主保留单本导出回调", src.contains("override fun export(position: Int)"))
        assertFalse("宿主不再装配旧 ViewBinding", src.contains("ActivityCacheBookBinding"))
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp")).firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
}
