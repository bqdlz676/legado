package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CpcActivity 字体族收口守卫（纯 JVM 源码断言，不触 Android / Compose / 配置）。
 *
 * 背景：SCREEN-SERIF-186 把屏内裸 FontFamily.Serif/SansSerif 收口到 InkFonts 槽；
 * 本件钉住源码不再残留裸族字面量，且字体族必须经 InkFonts 槽取用。
 *
 * 断言纪律：
 *  - 只断言裸族字面量缺席与 InkFonts. 槽引用在场；
 *  - 字号 / 字重 / 行高 / 颜色随生产源码保留，测试不复制副本、不做断言。
 */
class CpcActivityFamilyGuardTest {

    // sourceRoot 先于引用它的属性声明；候选兼容 CI 仓库根 cwd 与本地 app 内 cwd。
    private val sourceRoot: File
        get() = listOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory } ?: File("app/src/main/java")

    private val relativePath = "io/legado/app/ui/tool/cpc/CpcActivity.kt"

    private val source: String
        get() = readSource(relativePath)

    @Test
    fun `source file exists under source root`() {
        val file = File(sourceRoot, relativePath)
        assertTrue("源码文件必须存在: $relativePath", file.isFile)
    }

    @Test
    fun `no bare serif or sans serif family remains`() {
        assertFalse("源码不得残留裸 Serif 字体族", source.contains("Serif"))
        assertFalse("源码不得残留裸 SansSerif 字体族", source.contains("SansSerif"))
    }

    @Test
    fun `families come from InkFonts slots`() {
        assertTrue("字体族必须经 InkFonts 槽引用", source.contains("InkFonts."))
    }

    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码文件必须存在: $relPath", file.isFile)
        return file.readText()
    }
}
