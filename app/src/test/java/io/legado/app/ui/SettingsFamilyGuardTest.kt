package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 设置层字体族收口守卫（SCREEN-SERIF-TOKEN-34）：
 *  - SettingSheets / SettingControls 两处裸 FontFamily.Serif / SansSerif 必须全部收口到 InkFonts 槽位；
 *  - 禁止新增回退到系统裸族的写法；Monospace 等其他族不在本单收口范围，保留原样。
 * 纯 JVM：仅 junit + java.io.File，不引 android 包，不用 Assume。
 */
class SettingsFamilyGuardTest {

    @Test
    fun `settings sources use InkFonts slots not bare system families`() {
        sourceFiles.forEach { relative ->
            val file = File(sourceRoot, relative)
            assertTrue("missing main source $relative", file.isFile)
            val source = readSource(file)
            assertFalse("$relative 仍残留 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relative 仍残留 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relative 未接入 InkFonts 槽位", source.contains("InkFonts."))
        }
    }

    /** 以源码字符串为断言对象；helper 返回 String，不对 java.io.File 直接调 contains。 */
    private fun readSource(file: File): String = file.readText()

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
            "io/legado/app/ui/config/settings/SettingSheets.kt",
            "io/legado/app/ui/config/settings/SettingControls.kt",
        )
    }
}
