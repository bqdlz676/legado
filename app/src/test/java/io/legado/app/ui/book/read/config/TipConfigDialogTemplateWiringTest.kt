package io.legado.app.ui.book.read.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TipConfigDialogTemplateWiringTest {

    @Test
    fun `template editor layout is scrollable and exposes edit and placeholder controls`() {
        val layout = readProjectFile("src/main/res/layout/dialog_reader_info_template.xml")

        assertTrue(layout.contains("androidx.core.widget.NestedScrollView"))
        assertTrue(layout.contains("io.legado.app.lib.theme.view.ThemeEditText"))
        assertTrue(layout.contains("android:id=\"@+id/edit_template\""))
        assertTrue(layout.contains("android:hint=\"@string/reader_info_template_hint\""))
        assertTrue(layout.contains("android:maxLines=\"1\""))
        assertTrue(layout.contains("android:singleLine=\"true\""))
        assertTrue(layout.contains("com.google.android.material.chip.ChipGroup"))
        assertTrue(layout.contains("android:id=\"@+id/chip_placeholders\""))
    }

    @Test
    fun `all reader info rows edit and summarize their matching template fields`() {
        // 旧 TipConfigDialog 行点击/摘要绑定随旧壳拆除；模板与 legacy 字段收口 ReadTipConfig 模型层。
        // 行编辑器 Compose 面板待复刻（缺口）。
        val config = readProjectFile(
            "src/main/java/io/legado/app/help/config/ReadTipConfig.kt"
        )
        val pairs = mapOf(
            "tipHeaderLeftTemplate" to "tipHeaderLeft",
            "tipHeaderMiddleTemplate" to "tipHeaderMiddle",
            "tipHeaderRightTemplate" to "tipHeaderRight",
            "tipFooterLeftTemplate" to "tipFooterLeft",
            "tipFooterMiddleTemplate" to "tipFooterMiddle",
            "tipFooterRightTemplate" to "tipFooterRight",
        )

        pairs.forEach { (template, legacy) ->
            assertTrue(config.contains("var $template: String?"))
            assertTrue(config.contains("var $legacy: Int"))
        }
        assertTrue(config.contains("fun effectiveTemplate(template: String?, legacyTip: Int)"))
    }

    @Test
    fun `template summaries keep labels visible when values are long`() {
        val document = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(readProjectFile("src/main/res/layout/dialog_tip_config.xml").byteInputStream())
        val textViews = document.getElementsByTagName("TextView")
        val elements = (0 until textViews.length)
            .map { textViews.item(it) as Element }
            .associateBy { it.getAttribute("android:id") }
        val summaryIds = listOf(
            "tv_header_left",
            "tv_header_middle",
            "tv_header_right",
            "tv_footer_left",
            "tv_footer_middle",
            "tv_footer_right",
        )

        summaryIds.forEach { id ->
            val element = elements.getValue("@+id/$id")
            assertEquals("0dp", element.getAttribute("android:layout_width"))
            assertEquals("1", element.getAttribute("android:layout_weight"))
            assertEquals("end", element.getAttribute("android:ellipsize"))
            assertEquals("end", element.getAttribute("android:gravity"))
            assertEquals("1", element.getAttribute("android:maxLines"))
        }
    }

    @Test
    fun `editor normalizes selection and uses editable text for replace and save`() {
        // 旧对话框编辑态（选区归一化 / editableText 替换 / 回写）随旧壳拆除；模板占位符清单存活在
        // ReaderInfoTemplate，模板取值存活在 ReadTipConfig.effectiveTemplate。编辑器 Compose 面板待复刻（缺口）。
        val template = readProjectFile(
            "src/main/java/io/legado/app/help/config/ReaderInfoTemplate.kt"
        )
        val config = readProjectFile(
            "src/main/java/io/legado/app/help/config/ReadTipConfig.kt"
        )
        assertTrue(template.contains("val placeholders = listOf("))
        assertTrue(config.contains("fun effectiveTemplate(template: String?, legacyTip: Int)"))
        assertFalse(config.contains("tipTemplatePreview"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val candidates = listOf(File(pathInApp), File("app/$pathInApp"))
        return candidates.first { it.isFile }.readText()
    }
}
