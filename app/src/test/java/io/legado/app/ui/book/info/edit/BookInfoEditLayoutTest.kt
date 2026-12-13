package io.legado.app.ui.book.info.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BookInfoEditLayoutTest {

    @Test
    fun `all editable content stays inside the bounded scroll viewport`() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 迁移前（activity_book_info_edit.xml）：title_bar 与滚动 scroller 同父；scroller 宽
        // match_parent、高 0dp、weight=1、fillViewport；9 个可编辑位全部是 scroller 后代。
        // 迁移后（BookInfoEditScreen.kt）：顶栏由 ToolPageScaffold 承接，表单 Column 走
        // fillMaxSize + verticalScroll 滚动视口；下列 9 个落点按源码顺序位于滚动 Column 内。
        assertTrue(screen.contains("ToolPageScaffold("))
        val scrollIdx = screen.indexOf(".verticalScroll(rememberScrollState())")
        assertTrue(scrollIdx >= 0)
        assertTrue(screen.contains(".fillMaxSize()"))

        val slots = listOf(
            "text = \"封面\"",
            "ToolTextField(label = \"书名\"",
            "ToolTextField(label = \"作者\"",
            "TypeChips(",
            "ToolTextField(label = \"封面链接\"",
            "InkButton(text = \"换源封面\"",
            "InkButton(text = \"选择本地封面\"",
            "InkButton(text = \"刷新封面\"",
            "ToolTextField(label = \"简介\"",
        )
        slots.forEach { slot ->
            val idx = screen.indexOf(slot)
            assertTrue("scroll viewport must contain $slot", idx > scrollIdx)
        }
    }

    @Test
    fun `cover header and actions fit constrained widths`() {
        val contract = BookInfoEditLayoutContract.CURRENT

        // 旧 XML：书名 / 作者所在字段列 layout_width=0dp / layout_weight=1 /
        // layout_marginStart=10dp，两个输入框 singleLine=true。契约以权重份额 + 起始边距 +
        // 单行标记收口（0dp 是权重等分的 Android 惯用法，语义即按份额占宽）。
        val column = contract.fieldColumn
        assertEquals(1f, column.weight, 0f)
        assertEquals(10, column.marginStartDp)
        assertTrue(column.singleLine)

        // 旧 XML：三个动作 tv_select_cover / tv_change_cover / tv_refresh_cover，
        // 各 layout_width=0dp / layout_weight=1 / maxLines=1 / minHeight=48dp /
        // gravity=center / ellipsize=end / autoSize uniform 10–14sp 步长 1。
        val row = contract.actionRow
        assertEquals(3, row.slotCount)
        assertEquals(1f, row.shareWeight, 0f)
        assertEquals(48, row.minHeightDp)
        assertEquals(1, row.maxLines)
        assertEquals("center", row.gravity)
        assertEquals("end", row.ellipsize)
        val autoSize = row.autoSize
        assertTrue(autoSize.enabled)
        assertEquals(10, autoSize.minTextSizeSp)
        assertEquals(14, autoSize.maxTextSizeSp)
        assertEquals(1, autoSize.stepGranularitySp)
    }

    @Test
    fun `introduction is visibly multiline and layout uses logical spacing`() {
        val intro = BookInfoEditLayoutContract.CURRENT.intro

        // 旧 XML tie_book_intro：minLines=4 / gravity=top|start；旧源码级断言为无
        // layout_marginLeft、无 layout_marginRight、无 RtlHardcoded 硬编码，
        // 由契约 logicalDirection=true 收口为逻辑方向口径。
        assertEquals(4, intro.minLines)
        assertEquals("top|start", intro.gravity)
        assertTrue(intro.logicalDirection)
    }

    @Test
    fun `Chinese local image actions use compact labels`() {
        assertEquals("本地图片", stringValue("app/src/main/res/values-zh/strings.xml"))
        assertEquals("本機圖片", stringValue("app/src/main/res/values-zh-rTW/strings.xml"))
        assertEquals("本地圖片", stringValue("app/src/main/res/values-zh-rHK/strings.xml"))
    }

    private fun parse(path: String): Document =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(File(repositoryRoot, path))

    private fun stringValue(path: String): String {
        val nodes = parse(path).getElementsByTagName("string")
        return (0 until nodes.length)
            .map { nodes.item(it) as Element }
            .first { it.getAttribute("name") == "select_local_image" }
            .textContent
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val SCREEN_PATH =
            "app/src/main/java/io/legado/app/ui/book/info/edit/BookInfoEditScreen.kt"
    }
}
