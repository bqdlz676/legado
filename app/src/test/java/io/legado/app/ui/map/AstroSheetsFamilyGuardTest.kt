package io.legado.app.ui.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 两个星象半屏 Sheet 的字体族收口守卫（纯 JVM，读仓库源码，不触 Android）。
 *
 * 为什么要有这条：YuelingSheet / SkySheet 原先裸写 FontFamily.Serif，字体入口散落在各调用点；
 * 收口到 InkFonts 槽位后，本守卫防止后续改动把裸 Serif / SansSerif 再塞回这两个文件，
 * 也防止只改一半（槽位引用漏写）。
 *
 * 边界（刻意不做的事）：
 * - 不校验 Monospace 等其他族：契约允许原样保留，本单只收口 Serif / SansSerif；
 * - 不校验槽位角色归属（标题 / 正文）：角色判定在派单报告里逐处记录，视觉回归走真机链路。
 */
class AstroSheetsFamilyGuardTest {

    private companion object {
        const val REL_YUELING = "app/src/main/java/io/legado/app/ui/map/globe/astro/ui/YuelingSheet.kt"
        const val REL_SKY = "app/src/main/java/io/legado/app/ui/map/globe/astro/ui/SkySheet.kt"
    }

    /** 仓库根：先从启动目录向上找含 app/src/main/java 的目录；CI 工作目录兜底 /home/runner/work/legado/legado。 */
    private fun repositoryRoot(): File {
        val ciFallback = File("/home/runner/work/legado/legado")
        val start = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        val walk = generateSequence(start) { it.parentFile }.toList()
        return walk.firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: ciFallback.takeIf { File(it, "app/src/main/java").isDirectory }
            ?: error("找不到仓库根（候选须含 app/src/main/java；CI 兜底 $ciFallback）")
    }

    private fun readSource(rel: String): String {
        val file = File(repositoryRoot(), rel)
        assertTrue("源码必须存在：$rel", file.isFile)
        return file.readText()
    }

    @Test
    fun `两 Sheet 不含裸 Serif 与 SansSerif 且已接入 InkFonts 槽位`() {
        listOf(REL_YUELING, REL_SKY).forEach { rel ->
            val text = readSource(rel)
            assertFalse("$rel 不得残留 FontFamily.Serif", text.contains("FontFamily.Serif"))
            assertFalse("$rel 不得残留 FontFamily.SansSerif", text.contains("FontFamily.SansSerif"))
            assertTrue("$rel 必须引用 InkFonts 槽位", text.contains("InkFonts."))
        }
    }
}
