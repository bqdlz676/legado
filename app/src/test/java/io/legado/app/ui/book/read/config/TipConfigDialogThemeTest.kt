package io.legado.app.ui.book.read.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TipConfigDialogThemeTest {

    @Test
    fun `template placeholders do not construct material chip with appcompat context`() {
        // 旧 TipConfigDialog 的占位符徽章视图随旧壳拆除；占位符清单存活在 ReaderInfoTemplate，
        // 自定义徽章视图 AccentBgTextView 存活。Compose 占位符芯片待复刻（缺口），此处不允许回退 Material Chip 上下文。
        val template = readProjectFile(
            "src/main/java/io/legado/app/help/config/ReaderInfoTemplate.kt"
        )
        val widget = readProjectFile(
            "src/main/java/io/legado/app/ui/widget/text/AccentBgTextView.kt"
        )
        assertFalse(template.contains("Chip(requireContext())"))
        assertTrue(template.contains("val placeholders = listOf("))
        assertTrue(widget.contains("class AccentBgTextView"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
