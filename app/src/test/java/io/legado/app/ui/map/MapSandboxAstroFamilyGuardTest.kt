package io.legado.app.ui.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 屏面字体族收口守卫（SCREEN-SERIF-TOKEN-21）：
 *  - SandboxScreen / AstroInspectScreen 两处裸 FontFamily.Serif / SansSerif 必须全部收口到
 *    InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily）；
 *  - 禁止新增回退到系统裸族的写法；Monospace 等其他族不在本单收口范围，保留原样。
 * 纯 JVM：仅 junit + java.io.File，不引 android 包，不用 Assume / assumeTrue。
 */
class MapSandboxAstroFamilyGuardTest {

    @Test
    fun `sandbox and astro inspect sources use InkFonts slots not bare system families`() {
        sourceFiles.forEach { relative ->
            val sourceFile = File(sourceRoot, relative)
            val source = sourceFile.readText()
            assertTrue("missing main source $relative", sourceFile.isFile)
            assertFalse("$relative 仍残留 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relative 仍残留 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relative 未接入 InkFonts 槽位", source.contains("InkFonts."))
        }
    }

    private val sourceRoot: File by lazy {
        // CI cwd = 仓库根 /home/runner/work/legado/legado；本地 / IDE 下候选依次回退；
        // $GITHUB_WORKSPACE 兜底覆盖显式设置工作区的 CI 变体。
        val workspace = System.getenv("GITHUB_WORKSPACE")
        val candidates = buildList {
            add(File("app/src/main/java"))
            add(File("src/main/java"))
            add(File("../app/src/main/java"))
            if (workspace != null) add(File(workspace, "app/src/main/java"))
        }
        candidates.first { it.isDirectory }
    }

    private companion object {
        val sourceFiles = listOf(
            "io/legado/app/ui/map/sandbox/SandboxScreen.kt",
            "io/legado/app/ui/map/inspect/AstroInspectScreen.kt",
        )
    }
}
