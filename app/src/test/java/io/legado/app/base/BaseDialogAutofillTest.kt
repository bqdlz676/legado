package io.legado.app.base

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 对话框自动填充禁用接线契约静态扫描（纯 JVM，只用 org.junit；只读源码）。
 *
 * 覆盖：DialogFragment 窗口与 Activity 窗口一致，在 decorView 上关闭自动填充；断言以源码包含为准。
 */
class BaseDialogAutofillTest {

    @Test
    fun `dialog windows disable autofill like activity windows`() {
        val source = projectFile("src/main/java/io/legado/app/base/BaseDialogFragment.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains("dialog?.window?.decorView?.disableAutoFill()"))
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp")).first { it.isFile }
}
