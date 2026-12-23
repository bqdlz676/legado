package io.legado.app.ui.widget.dialog

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UrlOptionDialogContractTest {

    private val source by lazy {
        projectFile("src/main/java/io/legado/app/ui/widget/dialog/UrlOptionDialog.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .replace("\r\n", "\n")
    }

    @Test
    fun `request and response scripts use their matching setters`() {
        // 旧 binding.editJs / editBodyJs 链已由 UrlOptionState 快照取代；锚点校验 js / bodyJs 状态字段各归其 setter，无交叉接线。
        assertTrue(source.contains("setJs(current.js)"))
        assertTrue(source.contains("setBodyJs(current.bodyJs)"))
        assertFalse(source.contains("setJs(current.bodyJs)"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
