package io.legado.app.ui.book.manga

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 漫画阅读壳源码级契约断言。
 *
 * 验收口径：顶栏（返回 / 标题 / 更多）、底栏（上一章 / 下一章 / 进度 / 设置）、错误重试三处接缝
 * 在生产源码中真实存在；旧 `book_manga.xml` 全部菜单项 id 都挂进同一分发链路，不留不可达入口。
 * 断言字面量逐字抄自生产源，不做摘要改写；测试只读源码文本，不启 Compose / 不依赖 Android 框架。
 */
class MangaReaderShellContractTest {

    private val activitySource = projectFile(
        "src/main/java/io/legado/app/ui/book/manga/ReadMangaActivity.kt"
    ).readText()

    private val menuSource = projectFile(
        "src/main/java/io/legado/app/ui/book/read/MangaMenu.kt"
    ).readText()

    private val sheetSource = projectFile(
        "src/main/java/io/legado/app/ui/book/manga/MangaMoreMenuSheet.kt"
    ).readText()

    /** 旧系统溢出菜单 21 项：每项 id 必须在宿主分发函数中出现，保证 Compose 半屏可回传触达。 */
    private val legacyMenuIds = listOf(
        "menu_change_source",
        "menu_catalog",
        "menu_refresh",
        "menu_download",
        "menu_pre_manga_number",
        "menu_disable_manga_scale",
        "menu_manga_long_click_save_image",
        "menu_disable_click_scroll",
        "menu_enable_auto_page",
        "menu_manga_auto_page_speed",
        "menu_manga_footer_config",
        "menu_enable_horizontal_scroll",
        "menu_manga_right_to_left",
        "menu_manga_color_filter",
        "menu_enable_auto_scroll",
        "menu_hide_manga_title",
        "menu_epaper_manga",
        "menu_epaper_manga_setting",
        "menu_disable_horizontal_page_snap",
        "menu_disable_manga_page_anim",
        "menu_gray_manga",
    )

    @Test
    fun `top bar exposes back title and more seams`() {
        // 顶栏回调接缝：返回 / 更多入口从 Activity 一路传到菜单浮层。
        assertTrue(menuSource.contains("onBack: () -> Unit"))
        assertTrue(menuSource.contains("onOpenMore: () -> Unit"))
        assertTrue(activitySource.contains("onBack = { finish() }"))
        assertTrue(activitySource.contains("onOpenMore = { moreVisible = true }"))
        // 返回箭头与书名标题在顶栏组合树内。
        assertTrue(menuSource.contains("R.drawable.ic_arrow_back"))
        assertTrue(menuSource.contains("menu.bookName"))
    }

    @Test
    fun `bottom bar exposes prev next seek and settings seams`() {
        // 上一章 / 下一章 / 滑杆沿用既有底栏条目；设置入口挂到「更多」半屏。
        assertTrue(menuSource.contains("R.string.previous_chapter"))
        assertTrue(menuSource.contains("R.string.next_chapter"))
        assertTrue(menuSource.contains("MenuSeekBar(menu, Modifier.weight(1f))"))
        assertTrue(menuSource.contains("R.drawable.ic_settings"))
    }

    @Test
    fun `retry and empty state seams exist in shell`() {
        // 失败可重试：重试文案开关与整片可点回调在壳层真实接线。
        assertTrue(activitySource.contains("retryButtonVisible"))
        assertTrue(activitySource.contains("onRetry = {"))
        assertTrue(activitySource.contains("ReadManga.loadOrUpContent()"))
        // 空章节兜底态与加载态分支在场。
        assertTrue(activitySource.contains("emptyChapterVisible"))
        assertTrue(activitySource.contains("loadingVisible"))
    }

    @Test
    fun `legacy menu actions are all reachable through dispatch`() {
        assertTrue(activitySource.contains("private fun dispatchMangaOption(itemId: Int)"))
        legacyMenuIds.forEach { id ->
            assertTrue("旧菜单项 $id 未接入 Compose 分发链路", activitySource.contains("R.id.$id"))
        }
        // 半屏条目契约与渲染件在场。
        assertTrue(sheetSource.contains("fun MangaMoreMenuSheet("))
        assertTrue(sheetSource.contains("internal data class MangaOption("))
        assertTrue(activitySource.contains("MangaMoreMenuSheet("))
        assertTrue(activitySource.contains("onMoreOption = { optionId ->"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
