package io.legado.app.ui.menu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReaderMenuConfigContractTest {

    @Test
    fun readerOverflowUsesConfigAndKeepsHiddenActionsReachable() {
        // 溢出菜单装配与配置读取收口在 ReaderMenuController；拼读控制器 + Activity 两件。
        val source = read("src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt") +
            read("src/main/java/io/legado/app/ui/book/read/ReaderMenuController.kt")
        listOf(
            "override fun onShowActivityOverflowMenu(anchor: View, menu: Menu): Boolean",
            "loadReaderMenuConfig(activity)",
            "showReaderOverflowMenu(anchor, menu)",
            "showReaderMoreMenu(anchor, menu)",
            "readerOverflowItemsByKey()",
            "ACTION_READER_MORE",
            "ACTION_READER_CONFIG",
            "menu_reader_all_features)?.isVisible = true",
            "refreshReaderMenu()",
            "invalidateOptionsMenu()"
        ).forEach { expected -> assertTrue("missing $expected", source.contains(expected)) }
        assertFalse(source.contains("androidx.appcompat.widget.PopupMenu"))
    }

    @Test
    fun readerConfigSupportsSelectAllSlideSelectionAndReorder() {
        // R44 起旧 RecyclerView + ItemTouchHelper 拖拽 / DragSelectTouchHelper 滑动多选
        // 已由 Compose 面板（ReaderMenuConfigPanel）与壳层状态机
        // （ReaderMenuConfigDialog）承接；锚点取两件上的等价新符号，不回连旧 View 框架。
        val dialog = read(
            "src/main/java/io/legado/app/ui/book/read/config/ReaderMenuConfigDialog.kt"
        )
        val panel = read(
            "src/main/java/io/legado/app/ui/book/read/config/ReaderMenuConfigPanel.kt"
        )
        val source = dialog + panel
        listOf(
            // 全选 / 清空 / 重置：面板三按钮回传壳层落盘
            "onSelectAll",
            "onClearAll",
            "onReset",
            // 滑动框选：面板独立 pointerInput 识别器 + 壳层落笔 / 划过 / 收口回调
            "detectDragGestures",
            "onSlideBegin",
            "onSlideOver",
            "onSlideEnd",
            // 拖拽排序：长按识别器 + 壳层起手 / 移动 / 松手 / 取消回调
            "detectDragGesturesAfterLongPress",
            "onReorderBegin",
            "onReorderMove",
            "onReorderEnd",
            "onReorderCancel",
            // 同组换位：壳层 moveWithinGroup，跨组不落位；换位体双槽互换
            "moveWithinGroup",
            "out[a] = dst",
            "out[b] = src",
            "src.inPrimary != dst.inPrimary",
            // 单击勾选 / 落点命中 / 会话收口落盘 / 持久化口径
            "onToggle",
            "keyAtPoint",
            "persist(entries)",
            "saveReaderMenuConfig",
            // 手势落笔起手：面板 onDragStart 接到壳层对应回调
            "onDragStart = { onReorderBegin() }",
            "onDragStart = { onSlideBegin() }"
        ).forEach { expected -> assertTrue("missing $expected", source.contains(expected)) }
        assertTrue(dialog.contains("val orderedKeys = config.primary + config.more"))
        assertTrue(dialog.contains("orderedKeys.mapNotNull"))
    }

    @Test
    fun menuAndPreferenceExposeConfigurationEntry() {
        val menu = read("src/main/res/menu/book_read.xml")
        val preference = read("src/main/res/xml/pref_config_read.xml")
        val backupConfig = read("src/main/java/io/legado/app/help/storage/BackupConfig.kt")
        assertTrue(menu.contains("@+id/menu_reader_more"))
        assertTrue(menu.contains("@+id/menu_reader_all_features"))
        assertTrue(preference.contains("android:key=\"customReaderMenu\""))
        assertTrue(backupConfig.contains("PreferKey.readerMenuConfig"))
    }

    private fun read(path: String): String {
        return sequenceOf(File(path), File("app/$path"))
            .firstOrNull(File::isFile)
            ?.readText()
            ?.replace("\r\n", "\n")
            .orEmpty()
    }
}
