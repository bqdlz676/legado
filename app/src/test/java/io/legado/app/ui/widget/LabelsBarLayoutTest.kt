package io.legado.app.ui.widget

import io.legado.app.ui.book.explore.BookRowUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LabelsBarLayoutTest {

    @Test
    fun `book details wrap and center labels without a horizontal scroller`() {
        listOf(
            "app/src/main/res/layout/activity_book_info.xml",
            "app/src/main/res/layout-land/activity_book_info.xml"
        ).forEach { path ->
            val labels = labelsBar(path, "lb_kind")

            assertEquals("match_parent", labels.androidAttribute("layout_width"))
            assertEquals("row", labels.appAttribute("flexDirection"))
            assertEquals("wrap", labels.appAttribute("flexWrap"))
            assertEquals("center", labels.appAttribute("justifyContent"))
            assertEquals("center", labels.appAttribute("alignItems"))
            assertFalse(labels.hasAncestor("HorizontalScrollView"))
        }
    }

    @Test
    fun `search and explore results wrap labels within the available width`() {
        val state = LabelsRowUiState.from(listOf("小说", "文学"))

        // 旧 XML ll_kind：flexDirection=row / flexWrap=wrap / justifyContent=flex_start /
        // alignItems=center；契约收口为方向 / 换行 / 主轴交叉轴对齐与横纵间距档位。
        assertTrue(state.wrap)
        assertEquals(LabelsRowUiState.Direction.Row, state.direction)
        assertEquals(LabelsRowUiState.Justify.FlexStart, state.justifyContent)
        assertEquals(LabelsRowUiState.Align.Center, state.alignItems)
        assertEquals(2, LabelsRowUiState.TAG_GAP_DP)
        assertEquals(2, LabelsRowUiState.TAG_LINE_GAP_DP)
        assertEquals(listOf("小说", "文学"), state.labels)
        assertEquals(listOf(false, false), state.selected)

        // 旧 XML 顶锚 tv_author：标签行在元信息链中紧随作者行（跨件序位回链 BookRowUiState）。
        assertEquals(
            BookRowUiState.MetadataSlot.Author,
            BookRowUiState.metadataChain[0],
        )
        assertEquals(
            BookRowUiState.MetadataSlot.Labels,
            BookRowUiState.metadataChain[1],
        )
    }

    @Test
    fun `labels use flexbox and logical spacing`() {
        val source = File(
            repositoryRoot,
            "app/src/main/java/io/legado/app/ui/widget/LabelsBar.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains(": FlexboxLayout(context, attrs)"))
        assertTrue(source.contains("FlexboxLayout.LayoutParams("))
        assertTrue(source.contains("marginEnd ="))
        assertTrue(source.contains("flexWrap == FlexWrap.NOWRAP"))
        assertFalse(source.contains("setMargins("))
        assertFalse(source.contains("rightMargin"))
    }

    private fun labelsBar(path: String, id: String): Element {
        val document = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(File(repositoryRoot, path))
        val nodes = document.getElementsByTagName(LABELS_BAR)
        return (0 until nodes.length)
            .map { nodes.item(it) as Element }
            .first { it.androidAttribute("id").endsWith("/$id") }
    }

    private fun Element.androidAttribute(name: String): String =
        getAttributeNS(ANDROID_NAMESPACE, name)

    private fun Element.appAttribute(name: String): String =
        getAttributeNS(APP_NAMESPACE, name)

    private fun Element.hasAncestor(name: String): Boolean =
        generateSequence(parentNode) { it.parentNode }
            .any { it.nodeName.endsWith(name) }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val LABELS_BAR = "io.legado.app.ui.widget.LabelsBar"
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
        const val APP_NAMESPACE = "http://schemas.android.com/apk/res-auto"
    }
}
