package io.legado.app.ui.book.info

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书情页 Compose 装配档契约：
 * - 四档状态机 [resolveBookInfoStage] 纯函数覆盖 加载 / 失败重试 / 本地无此书 / 离线 / 内容；
 * - 控件清点条数与锚点回源；
 * - 简介折叠开关、换源 / 缓存回调透传。
 */
class BookInfoComposeScreenTest {

    // ── 四档状态机 ──

    @Test
    fun `stage resolves to loading while any network load is active`() {
        assertEquals(
            BookInfoStage.Loading,
            resolveBookInfoStage(bookPresent = false, loading = true, offline = false, failed = false),
        )
        assertEquals(
            BookInfoStage.Loading,
            resolveBookInfoStage(bookPresent = true, loading = true, offline = false, failed = true),
        )
    }

    @Test
    fun `stage resolves to error on explicit load failure when online`() {
        assertEquals(
            BookInfoStage.Error,
            resolveBookInfoStage(bookPresent = false, loading = false, offline = false, failed = true),
        )
        // 离线失败回落离线档，不进错误档。
        assertEquals(
            BookInfoStage.Offline,
            resolveBookInfoStage(bookPresent = false, loading = false, offline = true, failed = true),
        )
    }

    @Test
    fun `stage resolves to offline only when book is absent and network unavailable`() {
        assertEquals(
            BookInfoStage.Offline,
            resolveBookInfoStage(bookPresent = false, loading = false, offline = true, failed = false),
        )
        // 书已就位时离线不退全屏空态。
        assertEquals(
            BookInfoStage.Content,
            resolveBookInfoStage(bookPresent = true, loading = false, offline = true, failed = false),
        )
    }

    @Test
    fun `stage resolves to missing empty state when book absent and online`() {
        assertEquals(
            BookInfoStage.Missing,
            resolveBookInfoStage(bookPresent = false, loading = false, offline = false, failed = false),
        )
    }

    @Test
    fun `stage resolves to content once book is present`() {
        assertEquals(
            BookInfoStage.Content,
            resolveBookInfoStage(bookPresent = true, loading = false, offline = false, failed = false),
        )
    }

    // ── 控件清点 ──

    /**
     * 清点清单：15 项。前 13 项在装配层 / 渲染层有可回源锚点；评分书评、同类推荐在 Legado
     * 原版旧页即无节点，记录本档为已知空档，不补假控件。
     */
    private data class ControlInventory(
        val label: String,
        val anchor: String,
        val hasNode: Boolean,
    )

    private val inventory = listOf(
        ControlInventory("返回", "onBack", true),
        ControlInventory("封面", "onCoverClick", true),
        ControlInventory("书名", "onNameClick", true),
        ControlInventory("作者", "onAuthorClick", true),
        ControlInventory("题材状态标签", "onKindClick", true),
        ControlInventory("简介折叠", "onToggleIntro", true),
        ControlInventory("目录入口", "onViewToc", true),
        ControlInventory("开始阅读", "onRead", true),
        ControlInventory("加入书架", "onToggleShelf", true),
        ControlInventory("换源", "onChangeSource", true),
        ControlInventory("缓存清理", "onMenuClearCache", true),
        ControlInventory("朗读听书分流", "startReadActivity", true),
        ControlInventory("更多操作菜单", "OverflowDialog", true),
        ControlInventory("评分书评", "", false),
        ControlInventory("同类推荐", "", false),
    )

    @Test
    fun `control inventory keeps the fifteen enumerated controls`() {
        assertEquals(15, inventory.size)
        assertEquals(13, inventory.count { it.hasNode })
        assertEquals(2, inventory.count { !it.hasNode })
    }

    @Test
    fun `every anchored control has a wiring anchor in screen or activity source`() {
        val screen = readProjectFile(SCREEN_PATH)
        val inkScreen = readProjectFile(INK_SCREEN_PATH)
        val activity = readProjectFile(ACTIVITY_PATH)
        val combined = screen + inkScreen + activity

        inventory.filter { it.hasNode }.forEach { control ->
            assertTrue(
                "缺少控件锚点：${control.label} (${control.anchor})",
                combined.contains(control.anchor),
            )
        }
    }

    // ── 简介折叠开关 ──

    @Test
    fun `intro toggle flips expanded state and wires to the screen callback`() {
        val activity = readProjectFile(ACTIVITY_PATH)
        assertTrue(activity.contains("onToggleIntro = { toggleIntro() }"))
        assertTrue(activity.contains("introExpanded = !introExpanded"))
        // 折叠态随快照下发渲染层。
        assertTrue(activity.contains("uiState = uiState.copy(introExpanded = introExpanded"))

        val inkUi = BookInfoInkUi(
            name = "", author = "", origin = "", lasted = "", tocLine = "", groupText = "",
            kinds = emptyList(), introPresent = true, introCanCollapse = true,
            introExpanded = false, bookMissing = false, inShelf = false, isLocal = false,
            isWebFile = false, sourceExists = false, hasLogin = false, canUpdateTask = false,
            isLocalTxt = false, hasCustomBtn = false, canUpdateChecked = false,
            splitLongChecked = false, deleteAlertChecked = false, coverBook = null,
        )
        val expanded = inkUi.copy(introExpanded = true)
        assertFalse(inkUi.introExpanded)
        assertTrue(expanded.introExpanded)
    }

    // ── 换源 / 缓存回调透传 ──

    @Test
    fun `change source and clear cache actions wire to existing business handlers`() {
        val activity = readProjectFile(ACTIVITY_PATH)
        // 装配层动作 → 既有私有业务方法，实现不随画面搬迁。
        assertTrue(activity.contains("onChangeSource = { onChangeSource() }"))
        assertTrue(activity.contains("onMenuClearCache = { onMenuClearCache() }"))
        assertTrue(activity.contains("private fun onChangeSource()"))
        assertTrue(activity.contains("private fun onMenuClearCache()"))
        // 换源半屏与缓存清理走既有 VM 链路。
        assertTrue(activity.contains("SourceCompareSheetDialog.newInstance(book)"))
        assertTrue(activity.contains("viewModel.clearCache(it)"))

        val screen = readProjectFile(SCREEN_PATH)
        assertTrue(screen.contains("onChangeSource = actions.onChangeSource"))
        assertTrue(screen.contains("onMenuClearCache = actions.onMenuClearCache"))
    }

    // ── 加载态硬口径：不许再弹 waitDialog 挡屏 ──

    @Test
    fun `activity no longer shows a blocking wait dialog`() {
        val activity = readProjectFile(ACTIVITY_PATH)
        assertFalse(activity.contains("waitDialog.show()"))
        assertFalse(activity.contains("WaitDialog(this)"))
        // 阻塞加载折算进屏内骨架档。
        assertTrue(activity.contains("BookInfoStage.Loading"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }

    companion object {
        private const val SCREEN_PATH =
            "src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt"
        private const val INK_SCREEN_PATH =
            "src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt"
        private const val ACTIVITY_PATH =
            "src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt"
    }
}
