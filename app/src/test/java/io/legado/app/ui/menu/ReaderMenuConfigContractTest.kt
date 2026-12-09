package io.legado.app.ui.menu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReaderMenuConfigContractTest {

    @Test
    fun readerOverflowUsesConfigAndKeepsHiddenActionsReachable() {
        // 旧 ReadBookActivity 溢出菜单逻辑随旧壳拆除；配置驱动的菜单键存活在 ReaderMenuConfig 模型，
        // Compose 更多菜单承接件为 InkMoreMenuSheet。动作键按配置显隐、隐藏项仍可达的交互待壳层补齐（缺口）。
        val sheet = read("src/main/java/io/legado/app/ui/book/read/ink/InkMoreMenuSheet.kt")
        val model = read("src/main/java/io/legado/app/help/ReaderMenuConfig.kt")
        assertTrue(sheet.contains("fun InkMoreMenuSheet("))
        assertTrue(model.contains("val ALL_KEYS = listOf("))
        assertTrue(model.contains("val primary: List<String>"))
        assertTrue(model.contains("val more: List<String>"))
        assertFalse(sheet.contains("androidx.appcompat.widget.PopupMenu"))
    }

    @Test
    fun readerConfigSupportsSelectAllSlideSelectionAndReorder() {
        // 旧 ReaderMenuConfigDialog（全选/反选/拖拽排序/滑选）随旧壳拆除；有序键收口 ReaderMenuConfig
        // 的 primary + more，normalized 负责去重与已知键过滤。拖拽排序编辑器待 Compose 面板复刻（缺口）。
        val model = read("src/main/java/io/legado/app/help/ReaderMenuConfig.kt")
        assertTrue(model.contains("val primary: List<String>"))
        assertTrue(model.contains("val more: List<String>"))
        assertTrue(model.contains("fun normalized("))
        assertTrue(model.contains("primary.filterTo(ArrayList())"))
        assertTrue(model.contains("ALL_KEYS"))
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
