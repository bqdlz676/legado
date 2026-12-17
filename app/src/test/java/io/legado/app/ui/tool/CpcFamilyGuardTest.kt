package io.legado.app.ui.tool

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Cpc 屏面字体族收口守卫（SCREEN-SERIF-TOKEN-24）：
 *  - cpc 宿主 / 路线 / 根据地 / 年表四处主源码内裸 FontFamily.Serif / SansSerif
 *    必须全部收口到 InkFonts 槽位；
 *  - 禁止新增回退到系统裸族的写法；Monospace 不在本单收口范围，保留原样。
 * 纯 JVM：仅 org.junit + java.io.File，不引 android 包，不用 Assume。
 */
class CpcFamilyGuardTest {

    @Test
    fun `cpc sources use InkFonts slots not bare system families`() {
        sourceFiles.forEach { relative ->
            val sourceFile = File(sourceRoot, relative)
            assertTrue("missing main source $relative", sourceFile.isFile)
            val source = sourceFile.readText()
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
            "io/legado/app/ui/tool/cpc/CpcActivity.kt",
            "io/legado/app/ui/tool/cpc/CpcRoutesTab.kt",
            "io/legado/app/ui/tool/cpc/CpcSectionTab.kt",
            "io/legado/app/ui/tool/cpc/CpcTimelineTab.kt",
        )
    }
}
