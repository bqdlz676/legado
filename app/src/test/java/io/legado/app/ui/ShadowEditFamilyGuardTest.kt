package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 阴影编辑弹窗字体族收口守卫（纯 JVM，仅 org.junit 与 java.io.File，不引用 Android / Compose 类型）。
 *
 * 背景：SCREEN-SERIF-152 把 ShadowEditDialog.kt 内 3 处裸 FontFamily（2 Serif + 1 SansSerif）
 * 收口到 InkFonts 三槽；本单测防止后续改动回退到裸系统族，或把 serif 槽错塞进 sans 槽。
 *
 * 断言纪律：只读源码文本做族名锚点断言；不新写字号 / 字重 / 颜色副本。
 */
class ShadowEditFamilyGuardTest {

    // sourceRoot 先声明：下面 targetSource 属性引用它，声明顺序必须在前（避免前向引用）。
    private val sourceRoot: File? = listOf(
        File("app/src/main/java"),
        File("src/main/java"),
    ).firstOrNull { it.isDirectory }

    // 相对 sourceRoot 的包路径，不带 app/src/main/java 前缀。
    private val relPath = "io/legado/app/ui/book/read/ShadowEditDialog.kt"

    private val targetSource: String = readSource(relPath)

    @Test
    fun `source file exists under resolved source root`() {
        assertNotNull("源码根目录必须可解析（兼容仓库根 / app 子目录两种 CI cwd）", sourceRoot)
        val target = File(sourceRoot, relPath)
        assertTrue("目标源码文件必须存在：$relPath", target.isFile)
    }

    @Test
    fun `no bare Serif or SansSerif family remains`() {
        assertFalse("不得残留裸 FontFamily.Serif", targetSource.contains("FontFamily.Serif"))
        assertFalse("不得残留裸 FontFamily.SansSerif", targetSource.contains("FontFamily.SansSerif"))
        assertFalse("源码不得再出现 Serif 族名裸用", targetSource.contains("Serif"))
        assertFalse("源码不得再出现 SansSerif 族名裸用", targetSource.contains("SansSerif"))
    }

    @Test
    fun `font family delegates to InkFonts slots`() {
        assertTrue("必须引入 InkFonts", targetSource.contains("io.legado.app.ui.book.read.ink.InkFonts"))
        assertTrue("标题槽必须走 composeTitleFamily", targetSource.contains("InkFonts.composeTitleFamily"))
        assertTrue("正文标签槽必须走 composeFamily", targetSource.contains("InkFonts.composeFamily"))
        assertTrue("无衬线槽必须走 composeSansFamily", targetSource.contains("InkFonts.composeSansFamily"))
    }

    /** 读源码文本返回 String；不对 File 直接 .contains。 */
    private fun readSource(relPath: String): String {
        val root = sourceRoot ?: File("app/src/main/java")
        return File(root, relPath).readText()
    }
}
