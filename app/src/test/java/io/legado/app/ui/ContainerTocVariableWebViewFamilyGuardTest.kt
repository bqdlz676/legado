package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 四个弹窗壳组件字体族收口守卫（SCREEN-SERIF-95，纯 JVM 源码断言）。
 *
 * 断言纪律：
 *  - 只读取源码文本做字符串守卫，不加载 Compose / Android 类路径；
 *  - 候选根目录兼容 CI cwd（/home/runner/work/legado/legado，仓库根即 cwd）与本地模块目录；
 *  - relPath 相对 sourceRoot 书写，不带 app/src/main/java/ 前缀，避免路径翻倍。
 */
class ContainerTocVariableWebViewFamilyGuardTest {

    private val relPaths = listOf(
        "io/legado/app/ui/components/dialog/TextContainerDialog.kt",
        "io/legado/app/ui/components/dialog/TocRulePickerDialog.kt",
        "io/legado/app/ui/components/dialog/VariableDialog.kt",
        "io/legado/app/ui/components/dialog/WebViewContainer.kt",
    )

    private fun sourceRoot(): File {
        val cwd = File("").absoluteFile
        val candidates = listOf(
            File("app/src/main/java"),
            File("legado/app/src/main/java"),
            File(cwd, "app/src/main/java"),
            File(cwd.parentFile ?: cwd, "legado/app/src/main/java"),
        )
        return candidates.first { it.isDirectory }
    }

    private fun readSource(relPath: String): String {
        val file = File(sourceRoot(), relPath)
        assertTrue("源码文件必须存在: $relPath", file.isFile)
        return file.readText()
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
