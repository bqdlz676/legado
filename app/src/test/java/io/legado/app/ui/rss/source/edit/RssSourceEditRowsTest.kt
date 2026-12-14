package io.legado.app.ui.rss.source.edit

import io.legado.app.ui.rss.source.edit.ink.RssSourceEditRowContract
import io.legado.app.ui.widget.code.EditSafety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * RSS 源编辑列表 Compose 行件契约与退役收口测试（纯 JVM，不引 Compose / Android 视图）。
 *
 * 对账口径：旧 `item_source_edit.xml` / `item_source_edit_check_box.xml` 逐槽位 ——
 * 文本行 minHeight 48dp、水平 12dp、上下 12dp、多行；复选框根 padding 3dp、垂直 12dp、
 * 1dp `secondaryText` 分隔线；标签绑 `hint`、文案绑 `value`、勾选态取 `value.isTrue()`。
 */
class RssSourceEditRowsTest {

    private val contract = RssSourceEditRowContract.CURRENT

    @Test
    fun `edit row mirrors legacy text input layout slots`() {
        val row = contract.editRow
        assertEquals(48, row.minHeightDp)
        assertEquals(12, row.paddingHorizontalDp)
        assertEquals(12, row.paddingVerticalDp)
        assertTrue(row.multiline)
        assertEquals(EditSafety.PREVIEW_LINES, row.previewLines)
        assertEquals("hint", row.labelField)
        assertEquals("value", row.valueField)
    }

    @Test
    fun `check row mirrors legacy checkbox layout slots`() {
        val row = contract.checkRow
        assertEquals(3, row.rootPaddingDp)
        assertEquals(12, row.verticalPaddingDp)
        assertEquals(1, row.dividerHeightDp)
        assertEquals("secondaryText", row.dividerColorToken)
        assertEquals("hint", row.labelField)
        assertEquals("value.isTrue()", row.checkedSource)
    }

    @Test
    fun `adapter hosts compose rows and drops legacy bindings`() {
        val adapter = File(repositoryRoot, ADAPTER_PATH).readText()
        assertTrue(adapter.contains("RssSourceEditFieldRow("))
        assertTrue(adapter.contains("RssSourceCheckRow("))
        assertTrue(adapter.contains("EditSafety.isTooLongForInline(rawText)"))
        assertTrue(adapter.contains("R.string.large_text_placeholder"))
        assertTrue(adapter.contains("private var isUnsafeText = false"))
        assertFalse(adapter.contains("ItemSourceEditBinding"))
        assertFalse(adapter.contains("ItemSourceEditCheckBoxBinding"))
        assertFalse(adapter.contains("R.id.tag"))
        assertFalse(adapter.contains("addLegadoPattern"))
    }

    @Test
    fun `row components read palette tokens with no naked hex`() {
        val source = File(repositoryRoot, ROWS_PATH).readText()
        assertTrue(source.contains("io.legado.app.ui.rss.ink.rss"))
        assertFalse(HEX_COLOR.containsMatchIn(source))
    }

    @Test
    fun `retired checkbox layout and its ids have no residue`() {
        assertFalse(File(repositoryRoot, CHECK_BOX_LAYOUT_PATH).exists())
        val ids = File(repositoryRoot, IDS_PATH).readText()
        assertFalse(ids.contains("name=\"tag\""))
        assertFalse(ids.contains("name=\"tag2\""))
    }

    private companion object {
        const val ADAPTER_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditAdapter.kt"
        const val ROWS_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditRows.kt"
        const val CHECK_BOX_LAYOUT_PATH =
            "app/src/main/res/layout/item_source_edit_check_box.xml"
        const val IDS_PATH = "app/src/main/res/values/ids.xml"
        val HEX_COLOR = Regex("#[0-9a-fA-F]{3,8}\\b")
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
