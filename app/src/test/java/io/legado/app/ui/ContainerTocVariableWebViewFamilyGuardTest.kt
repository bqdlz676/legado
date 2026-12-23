package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 目录 / 变量 / 容器对话框字体族收口守卫（纯 JVM 源码字符串断言）。
 *
 * 〔工作目录兜底〕Gradle 单测 JVM 的 user.dir 可能是仓库根，也可能是 app 模块目录（CI 实测为 app/）。
 * 从 user.dir 逐级上溯找含 `app/src/main/java` 的仓库根，再拼 app/src/main/java + 相对类路径。
 */
class ContainerTocVariableWebViewFamilyGuardTest {

    /** 仓库根：从 user.dir 逐级上溯，找含 app/src/main/java 的目录；找不到回退当前目录。 */
    private val sourceRoot: File = run {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: File(".")
    }

    private val relPaths = listOf(
        "io/legado/app/ui/components/dialog/TextContainerDialog.kt",
        "io/legado/app/ui/components/dialog/TocRulePickerDialog.kt",
        "io/legado/app/ui/components/dialog/VariableDialog.kt",
        "io/legado/app/ui/components/dialog/WebViewContainer.kt",
    )

    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, "app/src/main/java/$relPath")
        assertTrue("源码文件必须存在: ${file.absolutePath}", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun `four dialog sources exist and are non-empty`() {
        relPaths.forEach { rel ->
            assertTrue("源码不得为空: $rel", readSource(rel).isNotBlank())
        }
    }

    @Test
    fun `four dialog sources carry no bare serif or sans platform family`() {
        relPaths.forEach { rel ->
            val source = readSource(rel)
            assertFalse("$rel 不得残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$rel 不得残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        }
    }

    @Test
    fun `four dialog sources route to InkFonts slots`() {
        relPaths.forEach { rel ->
            assertTrue("$rel 必须引用 InkFonts 槽位", readSource(rel).contains("InkFonts."))
        }
    }
}
