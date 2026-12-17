package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * InkExplore 屏字体族收口守卫（纯 JVM 源码字符串断言）。
 *
 * 〔工作目录兜底〕Gradle 单测 JVM 的 user.dir 可能是仓库根，也可能是 app 模块目录（CI 实测为 app/）。
 * 从 user.dir 逐级上溯找含 `app/src/main/java` 的仓库根；REL_PATH 写仓库根相对全路径，避免翻倍。
 */
class InkExploreFamilyGuardTest {

    /** 仓库根：从 user.dir 逐级上溯，找含 app/src/main/java 的目录；找不到回退当前目录。 */
    private val sourceRoot: File = run {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: File(".")
    }

    private val targetFile: File = File(sourceRoot, REL_PATH)

    @Test
    fun `explore screen has no bare serif or sans serif family`() {
        assertTrue("target source missing: ${targetFile.absolutePath}", targetFile.isFile)
        val source = targetFile.readText(Charsets.UTF_8)
        assertFalse("bare FontFamily.Serif must be closed", source.contains("FontFamily.Serif"))
        assertFalse("bare FontFamily.SansSerif must be closed", source.contains("FontFamily.SansSerif"))
        assertTrue("source must route through InkFonts slots", source.contains("InkFonts."))
    }

    private companion object {
        // 相对仓库根书写，含 app/src/main/java 前缀，与 sourceRoot 口径一致。
        const val REL_PATH = "app/src/main/java/io/legado/app/ui/main/explore/InkExploreScreen.kt"
    }
}
