package io.legado.app.ui.components.inkslate

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 画板字体 token 收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 画板两处组件——画布文字笔迹、顶栏工具名、底栏动作名——的族选择一律走
 * [io.legado.app.ui2.typo.typeface.TypographyTokens] 单源，组件内不再内联
 * 平台 Serif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现内联 Serif 族字面量；
 * ② 两文件都引用 TypographyTokens，并经 resolveFamily 取正文 BODY 角色族。
 */
class InkSlateFontTokenGuardTest {

    @Test
    fun `slate sources carry no inline serif family literal`() {
        val violations = mutableListOf<String>()
        slateSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add(relative)
        }
        assertTrue("画板组件不得内联 Serif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `slate sources resolve family through typography tokens`() {
        val violations = mutableListOf<String>()
        slateSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("TypographyTokens")) violations.add("$relative 未引用 TypographyTokens")
            if (!source.contains("resolveFamily(TypographyTokens.BODY)")) {
                violations.add("$relative 未经 resolveFamily 取 BODY 角色族")
            }
        }
        assertTrue("画板组件族选择必须走字体 token 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val slateSources = listOf(
            "io/legado/app/ui/components/inkslate/InkSlateCanvas.kt",
            "io/legado/app/ui/components/inkslate/InkSlateToolbar.kt",
        )
    }
}
