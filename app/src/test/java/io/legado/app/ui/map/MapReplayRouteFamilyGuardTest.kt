package io.legado.app.ui.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体槽位守卫：回放屏 / 投影巡游屏不得再出现裸 [FontFamily.Serif] / [FontFamily.SansSerif]，
 * 字体族必须收口到 [io.legado.app.ui.book.read.ink.InkFonts] 槽位。
 *
 * 纯 JVM：仅 junit + java.io.File，不引 android 类、不用 Assume/assumeTrue。
 * 根解析候选同时覆盖本地模块目录（app/ 为 cwd）与 CI 仓库根目录
 * （cwd = /home/runner/work/legado/legado），候选必须含 app/src/main/java。
 */
class MapReplayRouteFamilyGuardTest {

    @Test
    fun `replay and proj route screens route fonts through InkFonts slots`() {
        mainSources.forEach { relativePath ->
            val source = File(sourceRoot, relativePath)
            assertTrue("主源码缺失：$relativePath", source.isFile)
            val text = source.readText()

            assertFalse("不得再使用裸 FontFamily.Serif：$relativePath", text.contains("FontFamily.Serif"))
            assertFalse("不得再使用裸 FontFamily.SansSerif：$relativePath", text.contains("FontFamily.SansSerif"))
            assertTrue("字体族必须引用 InkFonts 槽位：$relativePath", text.contains("InkFonts."))
            assertTrue(
                "必须补 InkFonts 导入：$relativePath",
                text.contains("import io.legado.app.ui.book.read.ink.InkFonts")
            )
        }
    }

    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("../app/src/main/java"),
        ).first { it.isDirectory }
    }

    private companion object {
        val mainSources = listOf(
            "io/legado/app/ui/map/replay/ReplayScreen.kt",
            "io/legado/app/ui/map/replay/ReplayDashboard.kt",
            "io/legado/app/ui/map/replay/ReplayBgmChip.kt",
            "io/legado/app/ui/map/projroute/ProjRouteScreen.kt",
        )
    }
}
