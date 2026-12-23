package io.legado.app.ui.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 地图宿主屏面字体族收口守卫（SCREEN-SERIF-TOKEN-11）：
 * 两张宿主屏面——壳 [MapShellActivity] 与回放控制台 [ReplayConsole]——的字体族
 * 必须走 InkFonts 槽位，全文不得再出现裸 FontFamily.Serif / FontFamily.SansSerif。
 *
 * 纯 JVM 守卫：仅读源码文本，不引平台类、不按环境裁剪分支。
 * 根解析照同仓既有守卫：兼容模块目录（src/main/java）与 CI 仓库根（app/src/main/java）两种起点。
 */
class MapHostFamilyGuardTest {

    private val hostSources = listOf(
        "io/legado/app/ui/map/MapShellActivity.kt",
        "io/legado/app/ui/map/MapShellPane.kt",
        "io/legado/app/ui/map/MapShellLaunchCard.kt",
        "io/legado/app/ui/map/MapShellChrome.kt",
        "io/legado/app/ui/map/globe/host/ReplayConsole.kt",
    )

    @Test
    fun `host screens carry no bare serif or sans-serif family and wire InkFonts`() {
        hostSources.forEach { relative ->
            val source = File(sourceRoot, relative).readText()
            assertFalse("$relative 仍残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relative 仍残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relative 未接入 InkFonts 字体槽位", source.contains("InkFonts."))
        }
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
