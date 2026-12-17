package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-56 字体族收口守卫：
 *
 * 关联导入壳与星图署名件的裸 FontFamily.Serif / SansSerif 必须收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位；本测试只做 JVM 源码字符串断言，
 * 不触达 Android 框架、不依赖 Assume。
 */
class AssocHostSkyAttrFamilyGuardTest {

    @Test
    fun `host sheet and sky attribution resolve through InkFonts slots`() {
        guardedRelativePaths.forEach { relative ->
            val file = resolveSourceFile(relative)
            assertNotNull("source file must exist: $relative", file)
            val source = readSource(file!!)
            assertFalse("bare FontFamily.Serif must not remain: $relative", source.contains("FontFamily.Serif"))
            assertFalse("bare FontFamily.SansSerif must not remain: $relative", source.contains("FontFamily.SansSerif"))
            assertTrue("must reference an InkFonts slot: $relative", source.contains("InkFonts."))
        }
    }

    /** 按候选根目录定位源码文件；找不到返回 null，由测试断言显式兜底。 */
    private fun resolveSourceFile(relative: String): File? =
        sourceRootCandidates.firstOrNull { File(it, relative).isFile }

    /** helper 只返回源码字符串；断言一律作用于 String，禁止对 File 直接调 contains。 */
    private fun readSource(file: File): String = file.readText()

    private val sourceRootCandidates: List<File> = listOf(
        File("app/src/main/java"),
        File("src/main/java"),
        File("legado/app/src/main/java"),
    )

    private companion object {
        val guardedRelativePaths = listOf(
            "io/legado/app/ui/association/AssociationImportHost.kt",
            "io/legado/app/ui/map/globe/astro/ui/SkyAttribution.kt",
        )
    }
}
