package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 睡眠定时弹窗字体族收口护栏（纯 JVM 源码静态单测，仅依赖 org.junit 与 java.io.File，
 * 不引用 Android / Compose / Robolectric / MockK，亦可在 CI 仓库根目录直接跑）。
 *
 * 规格：SCREEN-SERIF-167——弹窗内状态行标签、分区标注、档位 chip 一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 正文族单源，组件内不再内联
 * 平台 Serif / SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 源码不再出现内联 Serif / SansSerif 族字面量；
 * ② 源码经 InkFonts 取族。
 */
class SleepTimerFamilyGuardTest {

    // sourceRoot 必须声明在引用它的 readSource 之前，满足构造顺序与规约核对。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    @Test
    fun `sleep timer dialog resolves family through InkFonts`() {
        val source = readSource(REL_PATH)
        assertFalse("弹窗组件不得内联 Serif 族字面量：$REL_PATH", source.contains("Serif"))
        assertFalse("弹窗组件不得内联 SansSerif 族字面量：$REL_PATH", source.contains("SansSerif"))
        assertTrue("弹窗组件必须经 InkFonts 取族：$REL_PATH", source.contains("InkFonts."))
    }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/components/dialog/SleepTimerDialog.kt"
    }
}
