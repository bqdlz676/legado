package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 屏幕裸字体族收口守卫（SCREEN-SERIF-118）。
 *
 * 纯 JVM 单测：仅依赖 junit 与 java.io.File，不接平台运行时、不做条件跳过、
 * 不挂模拟框架。sourceRoot 候选同时覆盖 CI 检出目录（cwd 即仓库根）与本地
 * Android Studio 运行目录（cwd 为 app/）；relPath 相对 sourceRoot 书写，
 * 不带 app/src/main/java/ 前缀。
 */
class BookGroupManageFamilyGuardTest {

    @Test
    fun `book group manage sheet closes bare serif and uses InkFonts slots`() {
        val file = File(sourceRoot(), REL_PATH)
        assertTrue("missing source: $REL_PATH", file.isFile)

        val source = readSource(REL_PATH)
        assertFalse("bare FontFamily.Serif must be closed", source.contains("FontFamily.Serif"))
        assertFalse("bare FontFamily.SansSerif must be closed", source.contains("FontFamily.SansSerif"))
        assertTrue("source must reference InkFonts slots", source.contains("InkFonts."))
    }

    /** 读源文件文本；断言一律对返回的 String 做 contains，不对 File 直接判。 */
    private fun readSource(relPath: String): String =
        File(sourceRoot(), relPath).readText()

    private fun sourceRoot(): File =
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/main/bookshelf/BookGroupManageSheet.kt"
    }
}
