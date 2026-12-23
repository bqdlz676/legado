package io.legado.app.ui.menu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 缓存页动作迁移契约测试（源码级断言，纯 JVM）。
 *
 * 口径：旧 AppCompat PopupMenu / options 菜单 / 行动作 View 随 4660aed62 Compose 化退役，
 * 起停动作改由 [io.legado.app.ui.book.cache.CacheActivity] 的 buildMenuActions() 挂到 CacheScreen 溢出菜单；
 * 本类只核对新接缝在场、旧控件无残留，业务起停口径（章节范围 / 停止 / 事件回灌）不变。
 */
class CachePopupActionMigrationTest {

    @Test
    fun `cache long press uses the shared vertical popup action menu`() {
        val source = readProjectFile(CACHE_ACTIVITY)

        // 旧平台弹窗链路无残留：import / 监听 / 构造 / 着色 / 旧菜单 inflate 都不应再出现。
        assertFalse(source.contains("import androidx.appcompat.widget.PopupMenu"))
        assertFalse(source.contains("PopupMenu.OnMenuItemClickListener"))
        assertFalse(source.contains("PopupMenu(this, it)"))
        assertFalse(source.contains("applyOpenTint"))
        assertFalse(source.contains("inflate(R.menu.book_cache_download)"))
        assertFalse(
            "Legacy cache menu resource should be removed",
            sequenceOf(File(LEGACY_MENU), File("app/$LEGACY_MENU")).any(File::isFile)
        )
        // 新接缝：两条下载动作在 buildMenuActions() 内按序注册，回调直挂宿主起停函数。
        assertOrdered(
            source,
            "label = getString(R.string.menu_download_after)",
            "label = getString(R.string.menu_download_all)"
        )
        assertContains(source, "onClick = ::startDownloadAfterCurrent")
        assertContains(source, "onClick = ::startDownloadAll")
    }

    @Test
    fun `cache download ranges and stop behavior remain unchanged`() {
        val source = readProjectFile(CACHE_ACTIVITY)
        val afterCurrent = section(
            source,
            "private fun startDownloadAfterCurrent()",
            "private fun startDownloadAll()"
        )
        val all = section(
            source,
            "private fun startDownloadAll()",
            "private fun confirmBulkCache()"
        )

        // 旧菜单 id 常量不再被引用。
        assertFalse(source.contains("R.id.menu_download_after"))
        assertFalse(source.contains("R.id.menu_download_all"))
        // 两档主动作：未在跑则挂起待确认，在跑则停止并回落未跑态。
        assertContains(afterCurrent, "confirmPendingAll = true")
        assertContains(afterCurrent, "pendingAll = false")
        assertContains(afterCurrent, "CacheBook.stop(this)")
        assertContains(afterCurrent, "cacheRunningState = false")
        assertContains(all, "confirmPendingAll = true")
        assertContains(all, "pendingAll = true")
        assertContains(all, "CacheBook.stop(this)")
        assertContains(all, "cacheRunningState = false")
        // 确认档批量起停：全本从第 0 章到末章，当前章之后从 durChapterIndex 到末章。
        assertTrue(Regex("""book,\s+0,\s+book\.lastChapterIndex""").containsMatchIn(source))
        assertContains(source, "CacheBook.start(this, book, book.durChapterIndex, book.lastChapterIndex)")
        assertContains(source, "cacheRunningState = CacheBook.isRun")
    }

    @Test
    fun `cache toolbar download state updates the action view accessibility label`() {
        val source = readProjectFile(CACHE_ACTIVITY)
        val observer = section(
            source,
            "observeEvent<String>(EventBus.UP_DOWNLOAD_STATE)",
            "observeEvent<Pair<Book, BookChapter>>(EventBus.SAVE_CONTENT)"
        )

        // 旧 options 菜单的 onPrepareOptionsMenu / updateDownloadMenuState / 行动作 contentDescription
        // 随 Compose 化整体退役，不再有对应控件；存活契约只剩：下载状态事件回灌运行态，
        // 开始 / 停止标签经 CacheLabels 透传给画面层。
        assertContains(observer, "cacheRunningState = CacheBook.isRun")
        assertContains(source, "startLabel = getString(R.string.download_start)")
        assertContains(source, "stopLabel = getString(R.string.stop)")
    }

    private fun section(source: String, start: String, end: String): String {
        val startIndex = source.indexOf(start)
        val endIndex = source.indexOf(end, startIndex + start.length)
        assertTrue("CacheActivity.kt should contain $start before $end", startIndex >= 0 && endIndex > startIndex)
        return source.substring(startIndex, endIndex)
    }

    private fun assertOrdered(source: String, vararg snippets: String) {
        var previous = -1
        snippets.forEach { snippet ->
            val current = source.indexOf(snippet, previous + 1)
            assertTrue("CacheActivity.kt should contain $snippet after the previous action", current > previous)
            previous = current
        }
    }

    private fun assertContains(source: String, expected: String) {
        assertTrue("CacheActivity.kt should contain $expected", source.contains(expected))
    }

    private fun readProjectFile(pathInApp: String): String =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?.readText()
            ?.replace("\r\n", "\n")
            .orEmpty()

    private companion object {
        const val CACHE_ACTIVITY = "src/main/java/io/legado/app/ui/book/cache/CacheActivity.kt"
        const val LEGACY_MENU = "src/main/res/menu/book_cache_download.xml"
    }
}
