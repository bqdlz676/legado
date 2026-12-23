package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-114 守卫：沙盘壳与马克思生平时间轴屏不得再留裸系统族
 * FontFamily.Serif / FontFamily.SansSerif，必须收口到 InkFonts 槽位族。
 * 纯 JVM 单测：仅 junit + java.io.File，不依赖 android.* / robolectric / mockk。
 */
class SandboxMarxTimelineFamilyGuardTest {

    @Test
    fun `sandbox and marx timeline use ink font slots`() {
        targets.forEach { relPath ->
            val file = File(sourceRoot, relPath)
            assertTrue("missing source file: $relPath", file.isFile)
            val source = readSource(relPath)
            assertFalse("$relPath 仍含裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relPath 仍含裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relPath 未引用 InkFonts 槽位族", source.contains("InkFonts."))
        }
    }

    /** 读取源文件文本；helper 返回 String，断言侧只对 String 做 contains，不对 File 直接 contains。 */
    private fun readSource(relPath: String): String =
        File(sourceRoot, relPath).readText()

    // 候选顺序：CI 工作目录 /home/runner/work/legado/legado 下为 app/src/main/java；
    // 本地模块目录下退化为 src/main/java。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val targets = listOf(
            "io/legado/app/ui/map/sandbox/SandboxScreen.kt",
            "io/legado/app/ui/tool/marx/MarxTimelineTab.kt",
        )
    }
}
