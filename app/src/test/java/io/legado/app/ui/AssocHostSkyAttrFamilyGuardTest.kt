package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-56 字体族收口守卫：
 *
 * 关联导入壳与星图署名件的裸 FontFamily.Serif / SansSerif 必须收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位；本测试只做 JVM 源码字符串断言，
 * 不触达 Android 框架、不依赖 Assume。
 *
 * 〔工作目录兜底〕Gradle 单测 JVM 的 user.dir 可能是仓库根，也可能是 app 模块目录（CI 实测为 app/）。
 * 统一从 user.dir 逐级上溯找含 `app/src/main/java` 的仓库根，再拼仓库根相对全路径，避免路径翻倍。
 */
class AssocHostSkyAttrFamilyGuardTest {

    /** 仓库根：从 user.dir 逐级上溯，找含 app/src/main/java 的目录；找不到回退当前目录。 */
    private val sourceRoot: File = run {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: File(".")
    }

    private val guardedRelativePaths = listOf(
        "app/src/main/java/io/legado/app/ui/association/AssociationImportHost.kt",
        "app/src/main/java/io/legado/app/ui/map/globe/astro/ui/SkyAttribution.kt",
    )

    @Test
    fun `host sheet and sky attribution resolve through InkFonts slots`() {
        guardedRelativePaths.forEach { relative ->
            val file = File(sourceRoot, relative)
            assertTrue("source file must exist: $relative", file.isFile)
            val source = file.readText(Charsets.UTF_8)
            assertFalse("bare FontFamily.Serif must not remain: $relative", source.contains("FontFamily.Serif"))
            assertFalse("bare FontFamily.SansSerif must not remain: $relative", source.contains("FontFamily.SansSerif"))
            assertTrue("must reference an InkFonts slot: $relative", source.contains("InkFonts."))
        }
    }
}
