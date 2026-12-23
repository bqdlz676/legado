package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 落文 · SCREEN-SERIF-102 屏幕裸字体族收口守卫（纯 JVM，仅 junit + java.io.File）。
 *
 * 钉死 PaintActivity / SkyActivity 两处页面不再出现裸 FontFamily.Serif / FontFamily.SansSerif，
 * 文案族统一走 InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily）；
 * 防后续重构把系统裸族接回 Compose 文案。本测试不引 Android / Compose / Robolectric / MockK 依赖。
 */
class PaintSkyFamilyGuardTest {

    private val root = sourceRoot()

    private val paintSource = readSource("io/legado/app/ui/main/PaintActivity.kt")
    private val skySource = readSource("io/legado/app/ui/map/astro/SkyActivity.kt")

    @Test
    fun `两个收口页面源码均存在`() {
        assertTrue(File(root, "io/legado/app/ui/main/PaintActivity.kt").isFile)
        assertTrue(File(root, "io/legado/app/ui/map/astro/SkyActivity.kt").isFile)
    }

    @Test
    fun `两个页面均无裸 FontFamily Serif 与 SansSerif 槽位`() {
        assertFalse(paintSource.contains("FontFamily.Serif"))
        assertFalse(paintSource.contains("FontFamily.SansSerif"))
        assertFalse(skySource.contains("FontFamily.Serif"))
        assertFalse(skySource.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `两个页面文案均接入 InkFonts 槽位`() {
        assertTrue(paintSource.contains("InkFonts."))
        assertTrue(skySource.contains("InkFonts."))
    }

    /** 读源码为 String；断言一律落在返回的 String 上，不对 File 直接做包含判断。 */
    private fun readSource(relPath: String): String = File(root, relPath).readText()

    /** 源码根候选：兼容本地沙箱 cwd 与 CI cwd /home/runner/work/legado/legado。 */
    private fun sourceRoot(): File {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        val candidates = listOf(
            File(cwd, "app/src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
            File(cwd.parentFile ?: cwd, "app/src/main/java"),
        )
        candidates.firstOrNull { it.isDirectory }?.let { return it }
        return generateSequence(cwd) { it.parentFile }
            .map { File(it, "app/src/main/java") }
            .first { it.isDirectory }
    }
}
