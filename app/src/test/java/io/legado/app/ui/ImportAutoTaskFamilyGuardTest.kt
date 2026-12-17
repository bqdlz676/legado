package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 自动任务导入弹窗字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 对应写码单 SCREEN-SERIF-157：[ImportAutoTaskDialog] 内三处裸平台族字面量
 * 一律收口到 [io.legado.app.ui.book.read.ink.InkFonts] 槽位（JSON 说明 / 列表行名走
 * composeFamily，弹窗主标题走 composeTitleFamily），组件内不再内联
 * FontFamily.Serif / SansSerif / Monospace。本测试以源码文本做负向 + 正向双向守护：
 * ① 目标文件不再出现裸 Serif / SansSerif / Monospace 族字面量；
 * ② 目标文件经 InkFonts 槽位取族。
 */
class ImportAutoTaskFamilyGuardTest {

    // sourceRoot 先声明，供下方 readSource 取用；兼容 CI 在仓库根或 app/ 目录启动。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    @Test
    fun `import dialog carries no inline bare family literal`() {
        val source = readSource(targetSource)
        assertTrue(
            "弹窗源码不得内联 FontFamily.Serif：$targetSource",
            !source.contains("FontFamily.Serif")
        )
        assertTrue(
            "弹窗源码不得内联 FontFamily.SansSerif：$targetSource",
            !source.contains("FontFamily.SansSerif")
        )
        assertTrue(
            "弹窗源码不得内联 FontFamily.Monospace：$targetSource",
            !source.contains("FontFamily.Monospace")
        )
    }

    @Test
    fun `import dialog resolves family through InkFonts slots`() {
        val source = readSource(targetSource)
        assertTrue(
            "弹窗族选择必须引用 InkFonts 槽位：$targetSource",
            source.contains("InkFonts.")
        )
    }

    private companion object {
        // 相对 sourceRoot 的路径，不带 app/src/main/java 前缀。
        const val targetSource = "io/legado/app/ui/autoTask/ImportAutoTaskDialog.kt"
    }
}
