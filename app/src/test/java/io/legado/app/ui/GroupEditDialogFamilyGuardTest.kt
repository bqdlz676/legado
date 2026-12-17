package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * GroupEditDialog 字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 弹窗内封面占位字与排序 chip 标签不再内联平台 Serif / SansSerif 族字面量，
 * 一律走 InkFonts 单源槽位：正文宋体 composeFamily、注音小字 sans composeSansFamily。
 * 本测试以源码文本做负向 + 正向双向守护：
 * ① 主文件不再出现 FontFamily.Serif / SansSerif / Monospace 字面量；
 * ② 主文件引用 InkFonts 并经其槽位取族。
 */
class GroupEditDialogFamilyGuardTest {

    // sourceRoot 先于引用它的 readSource 声明；候选兼容 CI 仓库根（app/src/main/java）与 app 目录（src/main/java）两种 cwd。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码缺失：$relPath", file.isFile)
        return file.readText()
    }

    @Test
    fun `group edit dialog carries no bare platform family literal`() {
        val source = readSource(REL_PATH)
        assertTrue("主文件不得内联 FontFamily.Serif", !source.contains("FontFamily.Serif"))
        assertTrue("主文件不得内联 FontFamily.SansSerif", !source.contains("FontFamily.SansSerif"))
        assertTrue("主文件不得内联 FontFamily.Monospace", !source.contains("FontFamily.Monospace"))
    }

    @Test
    fun `group edit dialog resolves family through InkFonts`() {
        val source = readSource(REL_PATH)
        assertTrue("主文件必须引用 InkFonts 单源槽位", source.contains("InkFonts."))
    }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/components/dialog/GroupEditDialog.kt"
    }
}
